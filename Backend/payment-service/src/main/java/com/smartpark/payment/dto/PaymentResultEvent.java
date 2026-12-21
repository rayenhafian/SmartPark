package com.smartpark.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Message publié dans RabbitMQ : PaymentSucceeded ou PaymentFailed (doc 3.7 et 5.5.4).
 * Consommé par MS4 (confirmer / libérer) et MS2 (notifier).
 */
public record PaymentResultEvent(
        String eventId,
        String eventType,
        String paymentRef,
        String reservationRef,
        String driverKeycloakId,
        BigDecimal amount,
        String currency,
        String status,
        String failureReason,
        LocalDateTime occurredAt) {

    public static final String SUCCEEDED = "PaymentSucceeded";
    public static final String FAILED = "PaymentFailed";
}
