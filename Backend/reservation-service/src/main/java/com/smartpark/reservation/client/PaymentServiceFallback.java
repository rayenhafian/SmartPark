package com.smartpark.reservation.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

@Component
class PaymentServiceFallback implements FallbackFactory<PaymentServiceClient> {

    private static final Logger log = LoggerFactory.getLogger(PaymentServiceFallback.class);
    private static final String SERVICE = "Service de paiement";

    @Override
    public PaymentServiceClient create(Throwable cause) {
        return new PaymentServiceClient() {
            @Override
            public PaymentInitiation initiate(PaymentRequest request) {
                throw FallbackErrors.unavailable(SERVICE, cause);
            }

            /** 409 après un paiement réussi : déjà remboursé (réponse perdue puis nouvelle tentative). */
            @Override
            public void refund(String paymentRef, RefundRequest request) {
                if (FallbackErrors.status(cause) != 409) {
                    throw FallbackErrors.unavailable(SERVICE, cause);
                }
                log.warn("Remboursement {} : {}", paymentRef, FallbackErrors.message(cause, "déjà effectué"));
            }
        };
    }
}
