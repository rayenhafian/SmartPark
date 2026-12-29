package com.smartpark.reservation.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartpark.reservation.entity.OutboxEvent;
import com.smartpark.reservation.entity.Reservation;
import com.smartpark.reservation.repository.OutboxEventRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Outbox : l'événement est écrit avec le changement de statut, puis publié par une tâche courte. */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outbox;
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    private final Clock clock;

    public OutboxPublisher(OutboxEventRepository outbox, RabbitTemplate rabbit, ObjectMapper mapper, Clock clock) {
        this.outbox = outbox;
        this.rabbit = rabbit;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** À appeler dans la transaction du changement de statut. */
    public void record(String type, Reservation r, String reason) {
        ReservationEvent event = ReservationEvent.of(type, r, reason, LocalDateTime.now(clock));
        OutboxEvent o = new OutboxEvent();
        o.setEventId(event.eventId());
        // ReservationCreated -> reservation.created
        o.setRoutingKey("reservation." + type.substring("Reservation".length()).toLowerCase());
        o.setOccurredAt(event.occurredAt());
        try {
            o.setPayload(mapper.writeValueAsString(event));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        outbox.save(o);
    }

    @Scheduled(fixedDelayString = "${reservation.outbox-delay-ms:2000}")
    public void publishPending() {
        for (OutboxEvent o : outbox.findTop100ByPublishedFalseOrderById()) {
            try {
                Message message = MessageBuilder.withBody(o.getPayload().getBytes(StandardCharsets.UTF_8))
                        .setContentType("application/json")
                        .setContentEncoding("UTF-8")
                        .setMessageId(o.getEventId())
                        .build();
                rabbit.invoke(ops -> {
                    ops.send(RabbitConfig.RESERVATION_EXCHANGE, o.getRoutingKey(), message);
                    ops.waitForConfirmsOrDie(5_000);
                    return null;
                });
                o.setPublished(true);
                outbox.save(o);
                log.info("{} publié ({})", o.getRoutingKey(), o.getEventId());
            } catch (Exception e) {
                log.warn("RabbitMQ indisponible, publication retentée plus tard : {}", e.getMessage());
                return;
            }
        }
    }
}
