package com.smartpark.reservation.service;

import com.smartpark.reservation.ReservationProperties;
import com.smartpark.reservation.client.ParkingServiceClient;
import com.smartpark.reservation.client.ParkingServiceClient.HoldRequest;
import com.smartpark.reservation.client.ParkingServiceClient.HoldResponse;
import com.smartpark.reservation.client.PaymentServiceClient;
import com.smartpark.reservation.client.PaymentServiceClient.PaymentInitiation;
import com.smartpark.reservation.client.PaymentServiceClient.PaymentRequest;
import com.smartpark.reservation.client.UserServiceClient;
import com.smartpark.reservation.client.UserServiceClient.DriverValidation;
import com.smartpark.reservation.dto.*;
import com.smartpark.reservation.entity.QrCode;
import com.smartpark.reservation.entity.Reservation;
import com.smartpark.reservation.entity.ReservationStatus;
import com.smartpark.reservation.exception.*;
import com.smartpark.reservation.messaging.OutboxPublisher;
import com.smartpark.reservation.repository.ReservationRepository;
import com.smartpark.reservation.security.AccessChecker;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Règles métier de MS4 (doc 5.4) : orchestre MS1, MS3 et MS5. */
@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    private final ReservationRepository reservations;
    private final ReservationLifecycle lifecycle;
    private final UserServiceClient users;
    private final ParkingServiceClient parking;
    private final PaymentServiceClient payment;
    private final QrCodeService qrCodes;
    private final OutboxPublisher events;
    private final AccessChecker access;
    private final ReservationProperties props;
    private final TransactionTemplate tx;

    public ReservationService(ReservationRepository reservations, ReservationLifecycle lifecycle,
                              UserServiceClient users, ParkingServiceClient parking, PaymentServiceClient payment,
                              QrCodeService qrCodes, OutboxPublisher events, AccessChecker access,
                              ReservationProperties props, PlatformTransactionManager tm) {
        this.reservations = reservations;
        this.lifecycle = lifecycle;
        this.users = users;
        this.parking = parking;
        this.payment = payment;
        this.qrCodes = qrCodes;
        this.events = events;
        this.access = access;
        this.props = props;
        this.tx = new TransactionTemplate(tm);
    }

    // ------------------------------------------------------------------ Création

    public CreateReservationResponse create(CreateReservationRequest req) {
        checkPeriod(req);
        String driver = access.currentSub();

        // 1. MS1 : conducteur valide
        DriverValidation validation = users.validateDriver(driver);
        if (validation == null || !validation.valid()) {
            throw new DriverRejectedException("Conducteur invalide ou désactivé");
        }

        // 2. MS3 : vérification et blocage atomique de la place
        String ref = UUID.randomUUID().toString();
        HoldResponse hold = parking.hold(req.parkingId(), new HoldRequest(ref, req.spotId(), req.startTime(),
                req.endTime(), props.holdDuration().toMinutes()));

        // 3. Réservation PENDING_PAYMENT + historique dans une même transaction
        Long id;
        try {
            id = tx.execute(s -> reservations.save(newReservation(ref, driver, req, hold)).getId());
        } catch (RuntimeException e) {
            releaseOrphan(hold.holdId());
            throw e;
        }

        // 4. MS5 : initiation du paiement. En échec, la place n'est pas gardée
        PaymentInitiation initiated;
        try {
            initiated = payment.initiate(new PaymentRequest(ref, driver, hold.amount(), currency(hold)));
        } catch (RuntimeException e) {
            lifecycle.update(id, r -> {
                if (r.getStatus() == ReservationStatus.PENDING_PAYMENT) {
                    lifecycle.close(r, ReservationStatus.PAYMENT_FAILED, "Service de paiement indisponible");
                }
                return null;
            });
            lifecycle.runPendingActions(id);
            throw e;
        }

        // 5. Référence de paiement + événement ReservationCreated
        return lifecycle.update(id, r -> {
            r.setPaymentReference(initiated.paymentRef());
            events.record("ReservationCreated", r, null);
            log.info("Réservation {} créée : place {}, {} {}", ref, r.getSpotNumber(), r.getAmount(), r.getCurrency());
            return CreateReservationResponse.from(r, initiated.checkoutUrl());
        });
    }

    private void checkPeriod(CreateReservationRequest req) {
        if (!req.startTime().isAfter(lifecycle.now())) {
            throw new BadRequestException("startTime : doit être dans le futur");
        }
        if (!req.endTime().isAfter(req.startTime())) {
            throw new BadRequestException("endTime : doit être postérieure à startTime");
        }
        if (Duration.between(req.startTime(), req.endTime()).compareTo(props.maxDuration()) > 0) {
            throw new BadRequestException("Durée maximale d'une réservation : " + props.maxDuration().toHours() + " heures");
        }
    }

    private Reservation newReservation(String ref, String driver, CreateReservationRequest req, HoldResponse hold) {
        LocalDateTime now = lifecycle.now();
        Reservation r = new Reservation();
        r.setReservationRef(ref);
        r.setDriverKeycloakId(driver);
        r.setParkingId(req.parkingId());
        r.setSpotId(hold.spotId());
        r.setSpotNumber(hold.spotNumber());
        r.setHoldId(hold.holdId());
        r.setVehiclePlate(req.vehiclePlate());
        r.setStartTime(req.startTime());
        r.setEndTime(req.endTime());
        r.setAmount(hold.amount());
        r.setCurrency(currency(hold));
        r.setExpiresAt(now.plus(props.holdDuration()));
        r.moveTo(ReservationStatus.PENDING_PAYMENT, "Création", now);
        return r;
    }

    private static String currency(HoldResponse hold) {
        return hold.currency() == null ? "TND" : hold.currency();
    }

    private void releaseOrphan(String holdId) {
        try {
            parking.release(holdId);
        } catch (RuntimeException e) {
            log.warn("Blocage {} non libéré, il expirera seul dans MS3 : {}", holdId, e.getMessage());
        }
    }

    // ------------------------------------------------------------------ Annulation

    public ReservationResponse cancel(Long id) {
        lifecycle.update(id, r -> {
            access.checkOwnerOrAdmin(r.getDriverKeycloakId());
            if (r.getStatus() == ReservationStatus.CONFIRMED
                    && lifecycle.now().isAfter(r.getStartTime().minus(props.cancelBefore()))) {
                throw new ConflictException("Annulation possible au plus tard "
                        + props.cancelBefore().toMinutes() + " minutes avant le début");
            }
            if (!r.getStatus().canMoveTo(ReservationStatus.CANCELLED)) {
                throw new ConflictException("Annulation impossible (statut " + r.getStatus() + ")");
            }
            lifecycle.close(r, ReservationStatus.CANCELLED, "Annulation du conducteur");
            return null;
        });
        lifecycle.runPendingActions(id);
        return lifecycle.update(id, ReservationResponse::from);
    }

    // ------------------------------------------------------------------ Consultation

    public ReservationResponse get(Long id) {
        return lifecycle.update(id, r -> {
            access.checkOwnerOrAdmin(r.getDriverKeycloakId());
            return ReservationResponse.from(r);
        });
    }

    public Page<ReservationResponse> mine(ReservationStatus status, Pageable pageable) {
        String driver = access.currentSub();
        return (status == null ? reservations.findByDriverKeycloakId(driver, pageable)
                : reservations.findByDriverKeycloakIdAndStatus(driver, status, pageable)).map(ReservationResponse::from);
    }

    public Page<ReservationResponse> list(ReservationStatus status, Pageable pageable) {
        return (status == null ? reservations.findAll(pageable)
                : reservations.findByStatus(status, pageable)).map(ReservationResponse::from);
    }

    public QrCodeResponse qrCode(Long id) {
        return lifecycle.update(id, r -> {
            access.checkOwnerOrAdmin(r.getDriverKeycloakId());
            QrCode qr = r.getQrCode();
            if (r.getStatus() != ReservationStatus.CONFIRMED || qr == null) {
                throw new ConflictException("QR code disponible uniquement pour une réservation confirmée");
            }
            return new QrCodeResponse(r.getReservationRef(), qr.getCode(), qr.getGeneratedAt(), qr.getValidUntil(),
                    "data:image/png;base64," + Base64.getEncoder().encodeToString(qrCodes.png(qr.getCode())));
        });
    }
}
