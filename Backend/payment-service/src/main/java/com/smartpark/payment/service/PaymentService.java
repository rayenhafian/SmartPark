package com.smartpark.payment.service;

import com.smartpark.payment.dto.*;
import com.smartpark.payment.entity.*;
import com.smartpark.payment.exception.BadRequestException;
import com.smartpark.payment.exception.ConflictException;
import com.smartpark.payment.exception.ProviderUnavailableException;
import com.smartpark.payment.exception.ResourceNotFoundException;
import com.smartpark.payment.provider.PaymentProviderClient;
import com.smartpark.payment.provider.PaymentProviderClient.ProviderInitResult;
import com.smartpark.payment.repository.PaymentRepository;
import com.smartpark.payment.repository.PaymentTransactionRepository;
import com.smartpark.payment.repository.RefundRepository;
import com.smartpark.payment.security.AccessChecker;
import java.math.BigDecimal;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Règles métier de MS5 (doc 5.5). Les appels au fournisseur sont faits HORS transaction base de données :
 * on enregistre d'abord, on appelle le fournisseur, puis on enregistre sa réponse.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final PaymentTransactionRepository transactions;
    private final RefundRepository refunds;
    private final PaymentProviderClient provider;
    private final PaymentResultService results;
    private final AccessChecker access;
    private final DriverVerifier driverVerifier;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;

    public PaymentService(PaymentRepository payments, PaymentTransactionRepository transactions,
                          RefundRepository refunds, PaymentProviderClient provider, PaymentResultService results,
                          AccessChecker access, DriverVerifier driverVerifier, PlatformTransactionManager tm) {
        this.payments = payments;
        this.transactions = transactions;
        this.refunds = refunds;
        this.provider = provider;
        this.results = results;
        this.access = access;
        this.driverVerifier = driverVerifier;
        this.tx = new TransactionTemplate(tm);
        this.readTx = new TransactionTemplate(tm);
        this.readTx.setReadOnly(true);
    }

    public record InitiationResult(InitiatePaymentResponse response, boolean created) {}

    // ------------------------------------------------------------------ Initiation (appel de MS4)

    public InitiationResult initiate(InitiatePaymentRequest req) {
        access.checkOwnerAdminOrService(req.driverKeycloakId());
        String currency = req.currency().toUpperCase();

        // Idempotence : une reservationRef déjà connue retourne le paiement existant (200)
        Optional<InitiatePaymentResponse> existing = findExisting(req, currency);
        if (existing.isPresent()) {
            return new InitiationResult(existing.get(), false);
        }

        // Chapitre 6 : conducteur vérifié auprès de MS1 (OpenFeign, nom Eureka "user-service")
        driverVerifier.checkActive(req.driverKeycloakId());

        // 1. Payment PENDING enregistré
        Long paymentId;
        try {
            paymentId = tx.execute(s -> {
                Payment p = new Payment();
                p.setPaymentRef(newPaymentRef());
                p.setReservationRef(req.reservationRef());
                p.setDriverKeycloakId(req.driverKeycloakId());
                p.setAmount(req.amount());
                p.setCurrency(currency);
                return payments.saveAndFlush(p).getId();
            });
        } catch (DataIntegrityViolationException e) {
            // Deux demandes simultanées pour la même réservation : on retourne celle qui a gagné
            return findExisting(req, currency).map(r -> new InitiationResult(r, false)).orElseThrow(() -> e);
        }
        String paymentRef = readTx.execute(s -> payments.findById(paymentId).orElseThrow().getPaymentRef());

        // 2. Appel HTTPS au fournisseur (pas de nouvelle tentative automatique)
        ProviderInitResult init;
        try {
            init = provider.initiate(paymentRef, req.amount(), currency);
        } catch (ProviderUnavailableException e) {
            // Fournisseur injoignable : FAILED + PaymentFailed + 503 (MS4 libère la place)
            results.fail(paymentId, PaymentResultService.REASON_PROVIDER_UNAVAILABLE);
            throw new ProviderUnavailableException("Service de paiement temporairement indisponible");
        }

        // 3. Transaction enregistrée avec la providerReference ; réponse 201 avec paymentRef et checkoutUrl
        InitiatePaymentResponse response = tx.execute(s -> {
            Payment p = payments.findById(paymentId).orElseThrow();
            PaymentTransaction t = new PaymentTransaction();
            t.setPayment(p);
            t.setProviderReference(init.providerReference());
            t.setCheckoutUrl(init.checkoutUrl());
            p.getTransactions().add(transactions.save(t));
            return InitiatePaymentResponse.from(p);
        });
        log.info("Paiement {} initié pour la réservation {} ({} {})", paymentRef, req.reservationRef(),
                req.amount(), currency);
        return new InitiationResult(response, true);
    }

    private Optional<InitiatePaymentResponse> findExisting(InitiatePaymentRequest req, String currency) {
        return readTx.execute(s -> payments.findByReservationRef(req.reservationRef()).map(p -> {
            if (p.getAmount().compareTo(req.amount()) != 0 || !p.getCurrency().equals(currency)) {
                throw new ConflictException("Un paiement existe déjà pour cette réservation avec un autre montant");
            }
            access.checkOwnerAdminOrService(p.getDriverKeycloakId());
            return InitiatePaymentResponse.from(p);
        }));
    }

    private String newPaymentRef() {
        String ref;
        do {
            ref = RefGenerator.next("PAY");
        } while (payments.existsByPaymentRef(ref));
        return ref;
    }

    // ------------------------------------------------------------------ Remboursement (appel de MS4)

    public RefundResponse refund(String paymentRef, RefundRequest req) {
        BigDecimal requested = req == null ? null : req.amount();
        String reason = req == null ? null : req.reason();

        // 1. Contrôles et Refund PENDING enregistré
        record Pending(Long refundId, String refundRef, String providerReference, BigDecimal amount) {}
        Pending pending = tx.execute(s -> {
            Payment p = find(paymentRef);
            access.checkOwnerAdminOrService(p.getDriverKeycloakId());
            if (p.getStatus() != PaymentStatus.SUCCEEDED && p.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
                throw new ConflictException("Paiement non remboursable (statut " + p.getStatus() + ")");
            }
            BigDecimal remaining = p.getAmount().subtract(p.reservedRefundAmount());
            BigDecimal amount = requested == null ? remaining : requested;
            if (amount.signum() <= 0) {
                throw remaining.signum() <= 0
                        ? new ConflictException("Paiement déjà entièrement remboursé")
                        : new BadRequestException("amount : doit être supérieur à 0");
            }
            if (amount.compareTo(remaining) > 0) {
                throw new ConflictException("Remboursement supérieur au montant payé (reste " + remaining + ")");
            }
            PaymentTransaction paid = p.getTransactions().stream()
                    .filter(t -> t.getStatus() == TransactionStatus.SUCCEEDED).findFirst()
                    .orElseThrow(() -> new ConflictException("Aucune transaction réussie à rembourser"));
            Refund r = new Refund();
            r.setPayment(p);
            r.setRefundRef(RefGenerator.next("RFD"));
            r.setAmount(amount);
            r.setReason(reason);
            r = refunds.save(r);
            p.getRefunds().add(r);
            return new Pending(r.getId(), r.getRefundRef(), paid.getProviderReference(), amount);
        });

        // 2. Appel au fournisseur ; en cas d'échec le remboursement reste PENDING et sera retenté
        attemptRefund(pending.refundId(), pending.providerReference(), pending.refundRef(), pending.amount(),
                Integer.MAX_VALUE);
        return readTx.execute(s -> RefundResponse.from(refunds.findById(pending.refundId()).orElseThrow()));
    }

    /** Une tentative de remboursement auprès du fournisseur. Utilisée aussi par la tâche planifiée. */
    public void attemptRefund(Long refundId, String providerReference, String refundRef, BigDecimal amount,
                              int maxAttempts) {
        boolean ok;
        try {
            provider.refund(providerReference, refundRef, amount);
            ok = true;
        } catch (ProviderUnavailableException e) {
            log.warn("Remboursement {} non abouti : {}", refundRef, e.getMessage());
            ok = false;
        }
        boolean succeeded = ok;
        tx.executeWithoutResult(s -> {
            Refund r = refunds.findById(refundId).orElseThrow();
            r.setAttempts(r.getAttempts() + 1);
            if (succeeded) {
                r.setStatus(RefundStatus.SUCCEEDED);
                Payment p = r.getPayment();
                p.setStatus(p.refundedAmount().compareTo(p.getAmount()) >= 0
                        ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED);
                payments.save(p);
                log.info("Remboursement {} effectué ({} {})", refundRef, amount, p.getCurrency());
            } else if (r.getAttempts() >= maxAttempts) {
                r.setStatus(RefundStatus.FAILED);
                log.error("ALERTE ADMIN : remboursement {} du paiement {} en échec après {} tentatives",
                        refundRef, r.getPayment().getPaymentRef(), r.getAttempts());
            }
            refunds.save(r);
        });
    }

    // ------------------------------------------------------------------ Consultation

    public PaymentResponse get(String paymentRef) {
        return readTx.execute(s -> {
            Payment p = find(paymentRef);
            access.checkOwnerOrAdmin(p.getDriverKeycloakId());
            return PaymentResponse.from(p);
        });
    }

    public Page<PaymentResponse> myPayments(Pageable pageable) {
        String sub = access.currentSub();
        return readTx.execute(s -> payments.findByDriverKeycloakId(sub, pageable).map(PaymentResponse::from));
    }

    public Page<PaymentResponse> list(Pageable pageable) {
        return readTx.execute(s -> payments.findAll(pageable).map(PaymentResponse::from));
    }

    public InvoiceResponse invoice(String paymentRef) {
        return readTx.execute(s -> {
            Payment p = find(paymentRef);
            access.checkOwnerOrAdmin(p.getDriverKeycloakId());
            if (p.getInvoice() == null) {
                throw new ConflictException("Facture disponible uniquement après un paiement réussi");
            }
            return InvoiceResponse.from(p.getInvoice());
        });
    }

    private Payment find(String paymentRef) {
        return payments.findByPaymentRef(paymentRef)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement introuvable"));
    }
}
