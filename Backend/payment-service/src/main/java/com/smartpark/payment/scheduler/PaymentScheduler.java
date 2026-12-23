package com.smartpark.payment.scheduler;

import com.smartpark.payment.PaymentProperties;
import com.smartpark.payment.entity.*;
import com.smartpark.payment.exception.ProviderUnavailableException;
import com.smartpark.payment.messaging.PaymentEventPublisher;
import com.smartpark.payment.provider.PaymentProviderClient;
import com.smartpark.payment.provider.PaymentProviderClient.ProviderStatusResult;
import com.smartpark.payment.repository.PaymentRepository;
import com.smartpark.payment.repository.RefundRepository;
import com.smartpark.payment.service.PaymentResultService;
import com.smartpark.payment.service.PaymentService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tâches planifiées de MS5 (doc 5.5.2 et 5.5.4) :
 * 1. republier les résultats dont eventPublished = false (RabbitMQ indisponible) ;
 * 2. interroger le fournisseur pour les paiements PENDING depuis plus de 5 min, FAILED (expiration) après 15 min ;
 * 3. retenter les remboursements PENDING, FAILED après plusieurs échecs (signalé à l'administrateur).
 */
@Component
public class PaymentScheduler {

    private static final Logger log = LoggerFactory.getLogger(PaymentScheduler.class);

    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final PaymentEventPublisher publisher;
    private final PaymentProviderClient provider;
    private final PaymentResultService results;
    private final PaymentService paymentService;
    private final PaymentProperties.Scheduler conf;
    private final TransactionTemplate readTx;

    public PaymentScheduler(PaymentRepository payments, RefundRepository refunds, PaymentEventPublisher publisher,
                            PaymentProviderClient provider, PaymentResultService results,
                            PaymentService paymentService, PaymentProperties props, PlatformTransactionManager tm) {
        this.payments = payments;
        this.refunds = refunds;
        this.publisher = publisher;
        this.provider = provider;
        this.results = results;
        this.paymentService = paymentService;
        this.conf = props.scheduler();
        this.readTx = new TransactionTemplate(tm);
        this.readTx.setReadOnly(true);
    }

    @Scheduled(fixedDelayString = "${payment.scheduler.fixed-delay-ms}", initialDelay = 30_000)
    public void republishUnpublishedEvents() {
        List<Long> ids = readTx.execute(s -> payments.findByEventPublishedFalseAndStatusIn(List.of(
                        PaymentStatus.SUCCEEDED, PaymentStatus.FAILED,
                        PaymentStatus.PARTIALLY_REFUNDED, PaymentStatus.REFUNDED))
                .stream().map(Payment::getId).toList());
        ids.forEach(publisher::publish);
    }

    @Scheduled(fixedDelayString = "${payment.scheduler.fixed-delay-ms}", initialDelay = 30_000)
    public void pollPendingPayments() {
        LocalDateTime now = LocalDateTime.now();
        record Pending(Long paymentId, Long transactionId, String providerReference, LocalDateTime createdAt) {}
        List<Pending> pending = readTx.execute(s -> payments
                .findByStatusAndCreatedAtBefore(PaymentStatus.PENDING, now.minus(conf.pollAfter()))
                .stream().map(p -> {
                    PaymentTransaction t = p.lastTransaction();
                    return new Pending(p.getId(), t == null ? null : t.getId(),
                            t == null ? null : t.getProviderReference(), p.getCreatedAt());
                }).toList());

        for (Pending p : pending) {
            boolean expired = p.createdAt().isBefore(now.minus(conf.expireAfter()));
            try {
                if (p.transactionId() != null) {
                    ProviderStatusResult r = provider.fetchStatus(p.providerReference());
                    if (r != null && ("SUCCEEDED".equals(r.status()) || "FAILED".equals(r.status()))) {
                        results.applyResult(p.transactionId(), r.status(), r.amount(), r.currency(),
                                r.resultCode(), null);
                        continue;
                    }
                }
            } catch (ProviderUnavailableException e) {
                log.warn("Interrogation du fournisseur impossible pour le paiement {} : {}", p.paymentId(),
                        e.getMessage());
            } catch (RuntimeException e) {
                log.error("Erreur pendant l'interrogation du paiement {}", p.paymentId(), e);
                continue;
            }
            if (expired) {
                log.info("Paiement {} sans résultat après {} : FAILED (expiration)", p.paymentId(), conf.expireAfter());
                results.fail(p.paymentId(), PaymentResultService.REASON_EXPIRED);
            }
        }
    }

    @Scheduled(fixedDelayString = "${payment.scheduler.fixed-delay-ms}", initialDelay = 45_000)
    public void retryPendingRefunds() {
        record Pending(Long id, String providerReference, String refundRef, BigDecimal amount) {}
        List<Pending> pending = readTx.execute(s -> refunds
                .findByStatusAndCreatedAtBefore(RefundStatus.PENDING, LocalDateTime.now().minusMinutes(1))
                .stream().map(r -> new Pending(r.getId(), r.getPayment().getTransactions().stream()
                        .filter(t -> t.getStatus() == TransactionStatus.SUCCEEDED)
                        .map(PaymentTransaction::getProviderReference).findFirst().orElse(null),
                        r.getRefundRef(), r.getAmount()))
                .toList());
        for (Pending r : pending) {
            try {
                paymentService.attemptRefund(r.id(), r.providerReference(), r.refundRef(), r.amount(),
                        conf.refundMaxAttempts());
            } catch (RuntimeException e) {
                log.error("Erreur pendant la reprise du remboursement {}", r.refundRef(), e);
            }
        }
    }
}
