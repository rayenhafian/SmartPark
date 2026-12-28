package com.smartpark.reservation.messaging;

import java.math.BigDecimal;

/** Message de MS5 (PaymentSucceeded ou PaymentFailed) : seuls les champs utiles à MS4 sont lus. */
public record PaymentResultEvent(String eventId, String eventType, String paymentRef, String reservationRef,
                                 BigDecimal amount, String currency, String failureReason) {
}
