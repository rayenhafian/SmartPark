package com.smartpark.payment.service;

import com.smartpark.payment.entity.*;
import com.smartpark.payment.messaging.PaymentResultRecorded;
import com.smartpark.payment.repository.InvoiceRepository;
import com.smartpark.payment.repository.PaymentRepository;
import com.smartpark.payment.repository.PaymentTransactionRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enregistre le résultat d'une transaction (webhook ou interrogation du fournisseur) et déclenche la
 * publication de PaymentSucceeded / PaymentFailed après le commit.
 */
@Service
@Transactional
public class PaymentResultService {

    private static final Logger log = LoggerFactory.getLogger(PaymentResultService.class);

    public static final String REASON_DECLINED = "DECLINED";
    public static final String REASON_EXPIRED = "EXPIRED";
    public static final String REASON_PROVIDER_UNAVAILABLE = "PROVIDER_UNAVAILABLE";
    public static final String REASON_AMOUNT_MISMATCH = "AMOUNT_MISMATCH";

    private final PaymentRepository payments;
    private final PaymentTransactionRepository transactions;
    private final InvoiceRepository invoices;
    private final ApplicationEventPublisher events;

    public PaymentResultService(PaymentRepository payments, PaymentTransactionRepository transactions,
                                InvoiceRepository invoices, ApplicationEventPublisher events) {
        this.payments = payments;
        this.transactions = transactions;
        this.invoices = invoices;
        this.events = events;
    }

    /**
     * @param status         SUCCEEDED, FAILED ou PENDING (PENDING = rien à faire)
     * @param webhookEventId null si le résultat vient de l'interrogation du fournisseur
     */
    public void applyResult(Long transactionId, String status, BigDecimal amount, String currency,
                            String resultCode, String webhookEventId) {
        PaymentTransaction t = transactions.findById(transactionId).orElseThrow();
        Payment p = t.getPayment();

        if ("PENDING".equals(status)) {
            return;
        }
        if (webhookEventId != null && t.getWebhookEventId() == null) {
            t.setWebhookEventId(webhookEventId);
        }

        boolean lateSuccessAfterExpiry = p.getStatus() == PaymentStatus.FAILED
                && REASON_EXPIRED.equals(p.getFailureReason()) && "SUCCEEDED".equals(status);
        if (p.getStatus() != PaymentStatus.PENDING && !lateSuccessAfterExpiry) {
            log.info("Résultat {} ignoré pour {} : paiement déjà {}", status, p.getPaymentRef(), p.getStatus());
            transactions.save(t);
            return;
        }

        t.setProviderResultCode(resultCode);
        t.setCompletedAt(LocalDateTime.now());

        // Le résultat n'est accepté que si le montant et la devise correspondent au paiement
        if (amount == null || amount.compareTo(p.getAmount()) != 0
                || (currency != null && !currency.equalsIgnoreCase(p.getCurrency()))) {
            log.warn("ANOMALIE paiement {} : montant reçu {} {} au lieu de {} {}", p.getPaymentRef(),
                    amount, currency, p.getAmount(), p.getCurrency());
            t.setStatus(TransactionStatus.FAILED);
            t.setProviderResultCode(REASON_AMOUNT_MISMATCH);
            if (p.getStatus() == PaymentStatus.PENDING) {
                markFailed(p, REASON_AMOUNT_MISMATCH);
            }
            transactions.save(t);
            return;
        }

        if ("SUCCEEDED".equals(status)) {
            if (lateSuccessAfterExpiry) {
                // Paiement abouti après l'expiration : on le déclare réussi, MS4 demandera le remboursement
                log.warn("ANOMALIE paiement {} : succès reçu après expiration", p.getPaymentRef());
                p.setFailureReason(null);
            }
            t.setStatus(TransactionStatus.SUCCEEDED);
            p.setStatus(PaymentStatus.SUCCEEDED);
            p.setEventPublished(false);
            issueInvoice(p);
        } else {
            t.setStatus(TransactionStatus.FAILED);
            p.setStatus(PaymentStatus.FAILED);
            p.setFailureReason(REASON_DECLINED);
            p.setEventPublished(false);
        }
        transactions.save(t);
        payments.save(p);
        events.publishEvent(new PaymentResultRecorded(p.getId()));
    }

    /** Passe un paiement PENDING en FAILED (expiration, fournisseur indisponible...) et publie PaymentFailed. */
    public void fail(Long paymentId, String reason) {
        Payment p = payments.findById(paymentId).orElseThrow();
        if (p.getStatus() != PaymentStatus.PENDING) {
            return;
        }
        PaymentTransaction t = p.lastTransaction();
        if (t != null && t.getStatus() == TransactionStatus.INITIATED) {
            t.setStatus(TransactionStatus.FAILED);
            t.setProviderResultCode(reason);
            t.setCompletedAt(LocalDateTime.now());
        }
        markFailed(p, reason);
    }

    private void markFailed(Payment p, String reason) {
        p.setStatus(PaymentStatus.FAILED);
        p.setFailureReason(reason);
        p.setEventPublished(false);
        payments.save(p);
        events.publishEvent(new PaymentResultRecorded(p.getId()));
    }

    private void issueInvoice(Payment p) {
        if (p.getInvoice() != null) {
            return;
        }
        Invoice i = new Invoice();
        i.setPayment(p);
        i.setInvoiceNumber(RefGenerator.next("INV"));
        i.setAmount(p.getAmount());
        i.setCurrency(p.getCurrency());
        i.setIssuedAt(LocalDateTime.now());
        p.setInvoice(invoices.save(i));
    }
}
