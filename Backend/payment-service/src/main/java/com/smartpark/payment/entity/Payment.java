package com.smartpark.payment.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Paiement d'une réservation (doc 5.5.2). Jamais supprimé : seul son statut change. */
@Entity
@Table(name = "payment", indexes = @Index(name = "idx_payment_driver", columnList = "driverKeycloakId"))
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String paymentRef;

    /** Référence de la réservation de MS4 : clé d'idempotence de l'initiation. */
    @Column(nullable = false, unique = true, length = 36)
    private String reservationRef;

    @Column(nullable = false)
    private String driverKeycloakId;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency = "TND";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentStatus status = PaymentStatus.PENDING;

    private String failureReason;

    /** true une fois PaymentSucceeded / PaymentFailed publié dans RabbitMQ. */
    @Column(nullable = false)
    private boolean eventPublished = false;

    @Version
    private Long version;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL)
    @OrderBy("createdAt ASC")
    private List<PaymentTransaction> transactions = new ArrayList<>();

    @OneToOne(mappedBy = "payment", cascade = CascadeType.ALL)
    private Invoice invoice;

    @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL)
    @OrderBy("createdAt ASC")
    private List<Refund> refunds = new ArrayList<>();

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /** Dernière tentative auprès du fournisseur (une transaction par tentative). */
    public PaymentTransaction lastTransaction() {
        return transactions.isEmpty() ? null : transactions.get(transactions.size() - 1);
    }

    /** Montant remboursé avec succès. */
    public BigDecimal refundedAmount() {
        return refunds.stream().filter(r -> r.getStatus() == RefundStatus.SUCCEEDED)
                .map(Refund::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Montant remboursé ou en cours de remboursement : sert à ne jamais dépasser le montant payé. */
    public BigDecimal reservedRefundAmount() {
        return refunds.stream().filter(r -> r.getStatus() != RefundStatus.FAILED)
                .map(Refund::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Long getId() { return id; }
    public String getPaymentRef() { return paymentRef; }
    public void setPaymentRef(String paymentRef) { this.paymentRef = paymentRef; }
    public String getReservationRef() { return reservationRef; }
    public void setReservationRef(String reservationRef) { this.reservationRef = reservationRef; }
    public String getDriverKeycloakId() { return driverKeycloakId; }
    public void setDriverKeycloakId(String driverKeycloakId) { this.driverKeycloakId = driverKeycloakId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public PaymentStatus getStatus() { return status; }
    public void setStatus(PaymentStatus status) { this.status = status; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public boolean isEventPublished() { return eventPublished; }
    public void setEventPublished(boolean eventPublished) { this.eventPublished = eventPublished; }
    public Long getVersion() { return version; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public List<PaymentTransaction> getTransactions() { return transactions; }
    public Invoice getInvoice() { return invoice; }
    public void setInvoice(Invoice invoice) { this.invoice = invoice; }
    public List<Refund> getRefunds() { return refunds; }
}
