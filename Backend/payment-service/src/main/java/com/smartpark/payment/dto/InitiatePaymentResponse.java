package com.smartpark.payment.dto;

import com.smartpark.payment.entity.Payment;
import com.smartpark.payment.entity.PaymentStatus;
import com.smartpark.payment.entity.PaymentTransaction;
import java.math.BigDecimal;

/** Réponse à MS4 : paymentRef + checkoutUrl pour présenter l'étape suivante au conducteur. */
public record InitiatePaymentResponse(String paymentRef, PaymentStatus status, BigDecimal amount,
                                      String currency, String checkoutUrl) {

    public static InitiatePaymentResponse from(Payment p) {
        PaymentTransaction t = p.lastTransaction();
        return new InitiatePaymentResponse(p.getPaymentRef(), p.getStatus(), p.getAmount(), p.getCurrency(),
                t == null ? null : t.getCheckoutUrl());
    }
}
