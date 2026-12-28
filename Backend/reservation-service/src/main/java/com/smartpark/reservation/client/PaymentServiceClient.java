package com.smartpark.reservation.client;

import java.math.BigDecimal;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** MS4 -> MS5 : initier et rembourser (doc 5.5.3). Aucune nouvelle tentative automatique sur un paiement. */
@FeignClient(name = "payment-service", fallbackFactory = PaymentServiceFallback.class)
public interface PaymentServiceClient {

    @PostMapping("/api/payments")
    PaymentInitiation initiate(@RequestBody PaymentRequest request);

    @PostMapping("/api/payments/{paymentRef}/refunds")
    void refund(@PathVariable("paymentRef") String paymentRef, @RequestBody RefundRequest request);

    record PaymentRequest(String reservationRef, String driverKeycloakId, BigDecimal amount, String currency) {}

    record PaymentInitiation(String paymentRef, String status, String checkoutUrl) {}

    record RefundRequest(BigDecimal amount, String reason) {}
}
