package com.smartpark.payment.dto;

import com.smartpark.payment.entity.Payment;
import com.smartpark.payment.entity.PaymentStatus;
import com.smartpark.payment.entity.PaymentTransaction;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Détail d'un paiement (consultation conducteur / administrateur). */
public record PaymentResponse(
        String paymentRef,
        String reservationRef,
        String driverKeycloakId,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        String failureReason,
        BigDecimal refundedAmount,
        String providerReference,
        String checkoutUrl,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static PaymentResponse from(Payment p) {
        PaymentTransaction t = p.lastTransaction();
        return new PaymentResponse(p.getPaymentRef(), p.getReservationRef(), p.getDriverKeycloakId(),
                p.getAmount(), p.getCurrency(), p.getStatus(), p.getFailureReason(), p.refundedAmount(),
                t == null ? null : t.getProviderReference(), t == null ? null : t.getCheckoutUrl(),
                p.getCreatedAt(), p.getUpdatedAt());
    }
}
