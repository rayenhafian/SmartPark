package com.smartpark.payment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartpark.payment.dto.WebhookPayload;
import com.smartpark.payment.entity.PaymentTransaction;
import com.smartpark.payment.exception.BadRequestException;
import com.smartpark.payment.exception.InvalidSignatureException;
import com.smartpark.payment.exception.ResourceNotFoundException;
import com.smartpark.payment.repository.PaymentTransactionRepository;
import com.smartpark.payment.security.WebhookSignatureVerifier;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Traitement du webhook du fournisseur (US17) : signature, doublons, référence, montant. */
@Service
public class WebhookService {

    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);
    private static final Set<String> FINAL_STATUSES = Set.of("SUCCEEDED", "FAILED");

    private final WebhookSignatureVerifier verifier;
    private final ObjectMapper mapper;
    private final PaymentTransactionRepository transactions;
    private final PaymentResultService results;

    public WebhookService(WebhookSignatureVerifier verifier, ObjectMapper mapper,
                          PaymentTransactionRepository transactions, PaymentResultService results) {
        this.verifier = verifier;
        this.mapper = mapper;
        this.transactions = transactions;
        this.results = results;
    }

    /** @return true si le webhook a été traité, false si c'était un doublon ignoré. */
    @Transactional
    public boolean handle(String rawBody, String signature) {
        // 1. Signature vérifiée AVANT tout traitement : sinon 401, aucun statut modifié
        try {
            verifier.verify(rawBody, signature);
        } catch (InvalidSignatureException e) {
            log.warn("Webhook rejeté : {}", e.getMessage());
            throw e;
        }

        // 2. Corps bien formé
        WebhookPayload w;
        try {
            w = mapper.readValue(rawBody, WebhookPayload.class);
        } catch (JsonProcessingException e) {
            throw new BadRequestException("Webhook mal formé");
        }
        if (w.eventId() == null || w.providerReference() == null || w.amount() == null
                || w.status() == null || !FINAL_STATUSES.contains(w.status())) {
            throw new BadRequestException("Webhook mal formé : eventId, providerReference, status et amount requis");
        }

        // 3. Idempotence : un webhookEventId déjà reçu est ignoré (200)
        if (transactions.existsByWebhookEventId(w.eventId())) {
            log.info("Webhook {} déjà reçu : ignoré", w.eventId());
            return false;
        }

        // 4. Référence externe connue
        PaymentTransaction t = transactions.findByProviderReference(w.providerReference())
                .orElseThrow(() -> {
                    log.warn("Webhook {} pour une providerReference inconnue : {}", w.eventId(), w.providerReference());
                    return new ResourceNotFoundException("Transaction inconnue");
                });

        // 5. Montant vérifié et statut mis à jour
        results.applyResult(t.getId(), w.status(), w.amount(), w.currency(), w.status(), w.eventId());
        return true;
    }
}
