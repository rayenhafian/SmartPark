package com.smartpark.payment.messaging;

import com.smartpark.payment.dto.PaymentResultEvent;
import com.smartpark.payment.entity.Payment;
import com.smartpark.payment.entity.PaymentStatus;
import com.smartpark.payment.repository.PaymentRepository;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Publie PaymentSucceeded / PaymentFailed APRÈS l'enregistrement du statut (doc 5.5.2).
 * Si RabbitMQ est indisponible, eventPublished reste false et PaymentScheduler retente : le résultat n'est pas perdu.
 */
@Component
public class PaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventPublisher.class);

    private final RabbitTemplate rabbit;
    private final PaymentRepository payments;
    private final TransactionTemplate newTx;

    public PaymentEventPublisher(RabbitTemplate rabbit, PaymentRepository payments, PlatformTransactionManager tm) {
        this.rabbit = rabbit;
        this.payments = payments;
        this.newTx = new TransactionTemplate(tm);
        this.newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Déclenché après le commit de la transaction qui a enregistré le résultat. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onResultRecorded(PaymentResultRecorded e) {
        publish(e.paymentId());
    }

    /** Publie l'événement d'un paiement si ce n'est pas déjà fait. Ne lève jamais d'exception. */
    public void publish(Long paymentId) {
        try {
            PaymentResultEvent event = newTx.execute(s -> payments.findById(paymentId)
                    .filter(p -> !p.isEventPublished())
                    .map(PaymentEventPublisher::toEvent)
                    .orElse(null));
            if (event == null) {
                return;
            }
            String routingKey = PaymentResultEvent.SUCCEEDED.equals(event.eventType())
                    ? RabbitConfig.RK_SUCCEEDED : RabbitConfig.RK_FAILED;

            // Publisher confirms : on n'écrit eventPublished = true que si le broker a accusé réception
            rabbit.invoke(ops -> {
                ops.convertAndSend(RabbitConfig.EXCHANGE, routingKey, event, m -> {
                    m.getMessageProperties().setMessageId(event.eventId());
                    m.getMessageProperties().setType(event.eventType());
                    m.getMessageProperties().setHeader("eventType", event.eventType());
                    return m;
                });
                ops.waitForConfirmsOrDie(5_000);
                return null;
            });

            newTx.executeWithoutResult(s -> payments.findById(paymentId).ifPresent(p -> {
                p.setEventPublished(true);
                payments.save(p);
            }));
            log.info("{} publié pour {} (réservation {})", event.eventType(), event.paymentRef(), event.reservationRef());
        } catch (Exception ex) {
            log.warn("Publication RabbitMQ impossible pour le paiement {}, nouvelle tentative planifiée : {}",
                    paymentId, ex.getMessage());
        }
    }

    static PaymentResultEvent toEvent(Payment p) {
        String type;
        if (p.getStatus() == PaymentStatus.FAILED) {
            type = PaymentResultEvent.FAILED;
        } else if (p.getStatus() == PaymentStatus.PENDING) {
            return null; // pas encore de résultat
        } else {
            type = PaymentResultEvent.SUCCEEDED; // SUCCEEDED, PARTIALLY_REFUNDED, REFUNDED : le paiement a réussi
        }
        // eventId déterministe : une republication garde le même id, les consommateurs dédoublonnent dessus
        String eventId = "evt-" + p.getPaymentRef() + "-" + (type.equals(PaymentResultEvent.SUCCEEDED) ? "S" : "F");
        return new PaymentResultEvent(eventId, type, p.getPaymentRef(), p.getReservationRef(),
                p.getDriverKeycloakId(), p.getAmount(), p.getCurrency(),
                type.equals(PaymentResultEvent.SUCCEEDED) ? "SUCCEEDED" : "FAILED",
                p.getFailureReason(), LocalDateTime.now());
    }
}
