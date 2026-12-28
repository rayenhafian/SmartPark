package com.smartpark.reservation.messaging;

import com.smartpark.reservation.exception.ConflictException;
import com.smartpark.reservation.exception.ResourceNotFoundException;
import com.smartpark.reservation.service.PaymentResultHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Résultat du paiement publié par MS5. Message non traitable : 3 essais (application.yml) puis DLQ. */
@Component
public class PaymentEventListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventListener.class);

    private final PaymentResultHandler handler;

    public PaymentEventListener(PaymentResultHandler handler) {
        this.handler = handler;
    }

    @RabbitListener(queues = RabbitConfig.PAYMENT_QUEUE)
    public void onPaymentResult(PaymentResultEvent event) {
        log.info("{} reçu pour la réservation {}", event.eventType(), event.reservationRef());
        try {
            switch (String.valueOf(event.eventType())) {
                case "PaymentSucceeded" -> handler.succeeded(event);
                case "PaymentFailed" -> handler.failed(event);
                default -> throw new AmqpRejectAndDontRequeueException("Type inconnu : " + event.eventType());
            }
        } catch (ResourceNotFoundException | ConflictException e) {
            log.error("Événement {} envoyé en DLQ : {}", event.eventId(), e.getMessage());
            throw new AmqpRejectAndDontRequeueException(e.getMessage(), e);
        }
    }
}
