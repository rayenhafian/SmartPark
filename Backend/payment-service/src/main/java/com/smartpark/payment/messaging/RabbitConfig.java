package com.smartpark.payment.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie RabbitMQ des événements de paiement (doc 3.7).
 * Exchange topic "smartpark.payment.events", clés "payment.succeeded" et "payment.failed".
 * Les files des consommateurs sont déclarées ici pour qu'aucun événement ne soit perdu si MS4 ou MS2
 * démarre après MS5. MS4 et MS2 consomment ces files sans les redéclarer avec d'autres arguments.
 */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "smartpark.payment.events";
    public static final String RK_SUCCEEDED = "payment.succeeded";
    public static final String RK_FAILED = "payment.failed";

    /** File consommée par MS4 (Reservation Service). */
    public static final String RESERVATION_QUEUE = "reservation.payment-events";
    /** File consommée par MS2 (AI Service, notifications). */
    public static final String AI_QUEUE = "ai.payment-events";

    /** Messages non traitables par MS4 (DLQ, doc 5.4.4). */
    public static final String DLX = "smartpark.payment.dlx";
    public static final String RESERVATION_DLQ = "reservation.payment-events.dlq";

    @Bean
    TopicExchange paymentExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    DirectExchange paymentDeadLetterExchange() {
        return new DirectExchange(DLX, true, false);
    }

    @Bean
    Queue reservationPaymentQueue() {
        return QueueBuilder.durable(RESERVATION_QUEUE)
                .deadLetterExchange(DLX)
                .deadLetterRoutingKey(RESERVATION_DLQ)
                .build();
    }

    @Bean
    Queue reservationPaymentDlq() {
        return QueueBuilder.durable(RESERVATION_DLQ).build();
    }

    @Bean
    Queue aiPaymentQueue() {
        return QueueBuilder.durable(AI_QUEUE).build();
    }

    @Bean
    Binding reservationBinding() {
        return BindingBuilder.bind(reservationPaymentQueue()).to(paymentExchange()).with("payment.*");
    }

    @Bean
    Binding aiBinding() {
        return BindingBuilder.bind(aiPaymentQueue()).to(paymentExchange()).with("payment.*");
    }

    @Bean
    Binding reservationDlqBinding() {
        return BindingBuilder.bind(reservationPaymentDlq()).to(paymentDeadLetterExchange()).with(RESERVATION_DLQ);
    }

    /** Messages en JSON (dates ISO grâce à l'ObjectMapper de Spring Boot). */
    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
