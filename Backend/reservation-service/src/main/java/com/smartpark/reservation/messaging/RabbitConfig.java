package com.smartpark.reservation.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chapitre 7. MS4 consomme la file "reservation.payment-events" et publie sur "smartpark.reservation.events".
 * Le consommateur déclare sa file : mêmes noms et mêmes arguments que MS5, donc sans conflit quel que soit
 * le service démarré en premier.
 */
@Configuration
public class RabbitConfig {

    public static final String PAYMENT_EXCHANGE = "smartpark.payment.events";
    public static final String PAYMENT_QUEUE = "reservation.payment-events";
    public static final String PAYMENT_DLX = "smartpark.payment.dlx";
    public static final String PAYMENT_DLQ = "reservation.payment-events.dlq";
    public static final String RESERVATION_EXCHANGE = "smartpark.reservation.events";

    @Bean
    Declarables paymentTopology() {
        TopicExchange exchange = new TopicExchange(PAYMENT_EXCHANGE, true, false);
        DirectExchange dlx = new DirectExchange(PAYMENT_DLX, true, false);
        Queue queue = QueueBuilder.durable(PAYMENT_QUEUE)
                .deadLetterExchange(PAYMENT_DLX).deadLetterRoutingKey(PAYMENT_DLQ).build();
        Queue dlq = QueueBuilder.durable(PAYMENT_DLQ).build();
        return new Declarables(exchange, dlx, queue, dlq,
                BindingBuilder.bind(queue).to(exchange).with("payment.*"),
                BindingBuilder.bind(dlq).to(dlx).with(PAYMENT_DLQ));
    }

    @Bean
    TopicExchange reservationExchange() {
        return new TopicExchange(RESERVATION_EXCHANGE, true, false);
    }

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
