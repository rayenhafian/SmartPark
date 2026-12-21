package com.smartpark.payment.dto;

import com.smartpark.payment.entity.Refund;
import com.smartpark.payment.entity.RefundStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RefundResponse(String refundRef, String paymentRef, BigDecimal amount, String currency,
                             RefundStatus status, String reason, LocalDateTime createdAt) {

    public static RefundResponse from(Refund r) {
        return new RefundResponse(r.getRefundRef(), r.getPayment().getPaymentRef(), r.getAmount(),
                r.getPayment().getCurrency(), r.getStatus(), r.getReason(), r.getCreatedAt());
    }
}
