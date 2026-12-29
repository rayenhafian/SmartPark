package com.smartpark.parking.messaging;

import com.smartpark.parking.service.HoldService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Réservation annulée ou expirée dans MS4 : la place est rendue même si l'appel HTTP de MS4 a échoué.
 * Message non traitable : 3 essais (application.yml) puis DLQ.
 */
@Component
public class ReservationEventListener {

    private static final Logger log = LoggerFactory.getLogger(ReservationEventListener.class);

    private final HoldService holds;

    public ReservationEventListener(HoldService holds) {
        this.holds = holds;
    }

    @RabbitListener(queues = RabbitConfig.RESERVATION_QUEUE)
    public void onReservationCancelled(ReservationCancelledEvent event) {
        if (!"ReservationCancelled".equals(event.eventType()) || event.reservationRef() == null) {
            throw new AmqpRejectAndDontRequeueException("Message inattendu : " + event.eventType());
        }
        log.info("ReservationCancelled reçu pour {}", event.reservationRef());
        holds.releaseByReservation(event.reservationRef());
    }
}
