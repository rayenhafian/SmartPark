package com.smartpark.payment.dto;

import com.smartpark.payment.entity.Invoice;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record InvoiceResponse(String invoiceNumber, String paymentRef, String reservationRef,
                              BigDecimal amount, String currency, LocalDateTime issuedAt) {

    public static InvoiceResponse from(Invoice i) {
        return new InvoiceResponse(i.getInvoiceNumber(), i.getPayment().getPaymentRef(),
                i.getPayment().getReservationRef(), i.getAmount(), i.getCurrency(), i.getIssuedAt());
    }
}
