package com.smartpark.parking.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Blocage d'une place demandé par MS4. MS3 ne connaît de la réservation que sa référence. */
@Entity
@Table(name = "spot_hold", indexes = {
        @Index(name = "idx_hold_spot_period", columnList = "spot_id, startTime, endTime"),
        @Index(name = "idx_hold_status_expires", columnList = "status, expiresAt")})
public class SpotHold {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    /** Clé d'idempotence : une seule demande de blocage par réservation. */
    @Column(nullable = false, unique = true, length = 36, updatable = false)
    private String reservationRef;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "spot_id", nullable = false, updatable = false)
    private ParkingSpot spot;

    /** sub du JWT à l'origine du blocage : lui seul (ou ADMIN) peut le libérer. */
    @Column(nullable = false, length = 64, updatable = false)
    private String heldBy;

    @Column(nullable = false)
    private LocalDateTime startTime;

    @Column(nullable = false)
    private LocalDateTime endTime;

    /** null une fois le blocage confirmé. */
    private LocalDateTime expiresAt;

    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private HoldStatus status = HoldStatus.HELD;

    protected SpotHold() {}

    public SpotHold(String reservationRef, ParkingSpot spot, String heldBy, LocalDateTime startTime,
                    LocalDateTime endTime, LocalDateTime expiresAt, BigDecimal amount, String currency) {
        this.reservationRef = reservationRef;
        this.spot = spot;
        this.heldBy = heldBy;
        this.startTime = startTime;
        this.endTime = endTime;
        this.expiresAt = expiresAt;
        this.amount = amount;
        this.currency = currency;
    }

    public boolean isExpired(LocalDateTime now) {
        return status == HoldStatus.HELD && !expiresAt.isAfter(now);
    }

    public void confirm() {
        status = HoldStatus.CONFIRMED;
        expiresAt = null;
    }

    public String getId() { return id; }
    public String getReservationRef() { return reservationRef; }
    public ParkingSpot getSpot() { return spot; }
    public String getHeldBy() { return heldBy; }
    public LocalDateTime getStartTime() { return startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public HoldStatus getStatus() { return status; }
}
