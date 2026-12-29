package com.smartpark.parking.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chapitre 7. MS3 publie sur "smartpark.parking.events" et consomme "parking.reservation-events", reliée à
 * l'exchange de MS4 (même nom et mêmes options : pas de conflit, quel que soit le service démarré en premier).
 */
@Configuration
public class RabbitConfig {

    public static final String PARKING_EXCHANGE = "smartpark.parking.events";
    public static final String OCCUPANCY_KEY = "parking.occupancy-updated";
    public static final String RESERVATION_EXCHANGE = "smartpark.reservation.events";
    public static final String RESERVATION_QUEUE = "parking.reservation-events";
    public static final String RESERVATION_DLX = "smartpark.reservation.dlx";
    public static final String RESERVATION_DLQ = "parking.reservation-events.dlq";

    @Bean
    Declarables reservationTopology() {
        TopicExchange exchange = new TopicExchange(RESERVATION_EXCHANGE, true, false);
        DirectExchange dlx = new DirectExchange(RESERVATION_DLX, true, false);
        Queue queue = QueueBuilder.durable(RESERVATION_QUEUE)
                .deadLetterExchange(RESERVATION_DLX).deadLetterRoutingKey(RESERVATION_DLQ).build();
        Queue dlq = QueueBuilder.durable(RESERVATION_DLQ).build();
        return new Declarables(exchange, dlx, queue, dlq,
                BindingBuilder.bind(queue).to(exchange).with("reservation.cancelled"),
                BindingBuilder.bind(dlq).to(dlx).with(RESERVATION_DLQ));
    }

    @Bean
    TopicExchange parkingExchange() {
        return new TopicExchange(PARKING_EXCHANGE, true, false);
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
