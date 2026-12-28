package com.smartpark.reservation.entity;

import com.smartpark.reservation.exception.ConflictException;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/** Réservation (doc 5.4.2). Jamais supprimée : seul son statut change. */
@Entity
@Table(name = "reservation", indexes = {
        @Index(name = "idx_reservation_driver", columnList = "driverKeycloakId"),
        @Index(name = "idx_reservation_status", columnList = "status")})
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 36, updatable = false)
    private String reservationRef;

    @Column(nullable = false, length = 64, updatable = false)
    private String driverKeycloakId;

    @Column(nullable = false, length = 64)
    private String parkingId;

    @Column(nullable = false, length = 64)
    private String spotId;

    /** Numéro affiché au conducteur, copié depuis la réponse de MS3. */
    @Column(length = 30)
    private String spotNumber;

    @Column(nullable = false, unique = true, length = 64)
    private String holdId;

    @Column(length = 20)
    private String vehiclePlate;

    @Column(nullable = false)
    private LocalDateTime startTime;

    @Column(nullable = false)
    private LocalDateTime endTime;

    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency = "TND";

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    private LocalDateTime expiresAt;

    @Column(length = 40)
    private String paymentReference;

    /** Date de réception de PaymentSucceeded (null = rien n'est payé). */
    private LocalDateTime paidAt;

    private LocalDateTime cancelledAt;

    @Column(length = 100)
    private String cancellationReason;

    /** Libération du blocage MS3 à (re)tenter. */
    @Column(nullable = false)
    private boolean releasePending;

    /** Remboursement MS5 à (re)tenter. */
    @Column(nullable = false)
    private boolean refundPending;

    @Version
    @Column(nullable = false)
    private Long version;

    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<ReservationStatusHistory> history = new ArrayList<>();

    @OneToOne(mappedBy = "reservation", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private QrCode qrCode;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public String getReservationRef() { return reservationRef; }
    public void setReservationRef(String reservationRef) { this.reservationRef = reservationRef; }
    public String getDriverKeycloakId() { return driverKeycloakId; }
    public void setDriverKeycloakId(String driverKeycloakId) { this.driverKeycloakId = driverKeycloakId; }
    public String getParkingId() { return parkingId; }
    public void setParkingId(String parkingId) { this.parkingId = parkingId; }
    public String getSpotId() { return spotId; }
    public void setSpotId(String spotId) { this.spotId = spotId; }
    public String getSpotNumber() { return spotNumber; }
    public void setSpotNumber(String spotNumber) { this.spotNumber = spotNumber; }
    public String getHoldId() { return holdId; }
    public void setHoldId(String holdId) { this.holdId = holdId; }
    public String getVehiclePlate() { return vehiclePlate; }
    public void setVehiclePlate(String vehiclePlate) { this.vehiclePlate = vehiclePlate; }
    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public void setEndTime(LocalDateTime endTime) { this.endTime = endTime; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public ReservationStatus getStatus() { return status; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
    public String getPaymentReference() { return paymentReference; }
    public void setPaymentReference(String paymentReference) { this.paymentReference = paymentReference; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public void setPaidAt(LocalDateTime paidAt) { this.paidAt = paidAt; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(LocalDateTime cancelledAt) { this.cancelledAt = cancelledAt; }
    public String getCancellationReason() { return cancellationReason; }
    public void setCancellationReason(String cancellationReason) { this.cancellationReason = cancellationReason; }
    public boolean isReleasePending() { return releasePending; }
    public void setReleasePending(boolean releasePending) { this.releasePending = releasePending; }
    public boolean isRefundPending() { return refundPending; }
    public void setRefundPending(boolean refundPending) { this.refundPending = refundPending; }
    public Long getVersion() { return version; }
    public List<ReservationStatusHistory> getHistory() { return history; }
    public QrCode getQrCode() { return qrCode; }
    public void setQrCode(QrCode qrCode) { this.qrCode = qrCode; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    /** Seul point de changement de statut : contrôle la transition et ajoute la ligne d'historique. */
    public void moveTo(ReservationStatus next, String reason, LocalDateTime at) {
        if (status != null && !status.canMoveTo(next)) {
            throw new ConflictException("Transition impossible : " + status + " vers " + next);
        }
        ReservationStatusHistory h = new ReservationStatusHistory();
        h.setReservation(this);
        h.setFromStatus(status);
        h.setToStatus(next);
        h.setReason(reason);
        h.setChangedAt(at);
        history.add(h);
        status = next;
    }
}
