package com.smartpark.payment.sandbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartpark.payment.PaymentProperties;
import com.smartpark.payment.security.WebhookSignatureVerifier;
import io.swagger.v3.oas.annotations.Hidden;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.HtmlUtils;

/**
 * FOURNISSEUR DE PAIEMENT SIMULÉ (environnement sandbox de démonstration, doc 1.7).
 * Aucun argent réel, aucune donnée de carte. Données en mémoire, perdues au redémarrage.
 * Joue le rôle du fournisseur externe : initiation, page de paiement, webhook signé HMAC, statut, remboursement.
 * Désactivé avec PAYMENT_SIMULATOR_ENABLED=false quand un vrai fournisseur sandbox est branché.
 */
@Hidden // outil de démonstration : hors du contrat OpenAPI de MS5 et non routé par la Gateway
@RestController
@RequestMapping("/sandbox")
@ConditionalOnProperty(prefix = "payment.simulator", name = "enabled", havingValue = "true")
public class SandboxProviderController {

    private static final Logger log = LoggerFactory.getLogger(SandboxProviderController.class);

    private final Map<String, SimTransaction> store = new ConcurrentHashMap<>();
    private final ObjectMapper mapper;
    private final String secret;
    private final String webhookUrl;
    private final String publicUrl;
    private final RestClient http = RestClient.create();

    public SandboxProviderController(ObjectMapper mapper, PaymentProperties props) {
        this.mapper = mapper;
        this.secret = props.webhook().secret();
        this.webhookUrl = props.simulator().webhookUrl();
        this.publicUrl = props.simulator().publicUrl();
    }

    static final class SimTransaction {
        final String providerReference;
        final String merchantReference;
        final BigDecimal amount;
        final String currency;
        volatile String status = "PENDING";
        volatile BigDecimal refunded = BigDecimal.ZERO;

        SimTransaction(String providerReference, String merchantReference, BigDecimal amount, String currency) {
            this.providerReference = providerReference;
            this.merchantReference = merchantReference;
            this.amount = amount;
            this.currency = currency;
        }
    }

    public record InitRequest(String merchantReference, BigDecimal amount, String currency) {}

    public record RefundBody(String refundReference, BigDecimal amount) {}

    // ---------------------------------------------------------------- API appelée par MS5

    @PostMapping("/transactions")
    public Map<String, Object> create(@RequestBody InitRequest req) {
        String ref = "tx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        store.put(ref, new SimTransaction(ref, req.merchantReference(), req.amount(), req.currency()));
        // Adresse publique (navigateur) : en Docker, MS4 appelle "payment-service:8084", inaccessible au navigateur
        String base = (publicUrl == null || publicUrl.isBlank())
                ? ServletUriComponentsBuilder.fromCurrentContextPath().toUriString() : publicUrl;
        String checkoutUrl = base.replaceAll("/+$", "") + "/sandbox/checkout/" + ref;
        log.info("[SIMULATEUR] transaction {} créée pour {} ({} {})", ref, req.merchantReference(),
                req.amount(), req.currency());
        return Map.of("providerReference", ref, "checkoutUrl", checkoutUrl);
    }

    @GetMapping("/transactions/{ref}")
    public Map<String, Object> status(@PathVariable String ref) {
        SimTransaction t = get(ref);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("providerReference", t.providerReference);
        m.put("status", t.status);
        m.put("amount", t.amount);
        m.put("currency", t.currency);
        m.put("resultCode", t.status);
        return m;
    }

    @PostMapping("/transactions/{ref}/refunds")
    public Map<String, Object> refund(@PathVariable String ref, @RequestBody RefundBody body) {
        SimTransaction t = get(ref);
        if (!"SUCCEEDED".equals(t.status) || t.refunded.add(body.amount()).compareTo(t.amount) > 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Remboursement refusé");
        }
        t.refunded = t.refunded.add(body.amount());
        log.info("[SIMULATEUR] remboursement {} de {} sur {}", body.refundReference(), body.amount(), ref);
        return Map.of("providerRefundId", "re_" + UUID.randomUUID().toString().substring(0, 8),
                "status", "SUCCEEDED");
    }

    // ---------------------------------------------------------------- Page de paiement (navigateur)

    @GetMapping(path = "/checkout/{ref}", produces = MediaType.TEXT_HTML_VALUE)
    public String checkout(@PathVariable String ref) {
        SimTransaction t = get(ref);
        String r = HtmlUtils.htmlEscape(ref);
        String body = "PENDING".equals(t.status)
                ? """
                  <p>Montant : <b>%s %s</b><br>Référence : %s</p>
                  <form method="post" action="/sandbox/checkout/%s?result=SUCCEEDED"><button class="ok">Payer</button></form>
                  <form method="post" action="/sandbox/checkout/%s?result=FAILED"><button class="ko">Refuser le paiement</button></form>
                  """.formatted(t.amount, HtmlUtils.htmlEscape(t.currency),
                        HtmlUtils.htmlEscape(t.merchantReference), r, r)
                : "<p>Transaction déjà traitée : <b>" + t.status + "</b></p>";
        return page(body);
    }

    @PostMapping(path = "/checkout/{ref}", produces = MediaType.TEXT_HTML_VALUE)
    public String pay(@PathVariable String ref, @RequestParam String result) {
        SimTransaction t = get(ref);
        if (!"PENDING".equals(t.status)) {
            return page("<p>Transaction déjà traitée : <b>" + t.status + "</b></p>");
        }
        if (!"SUCCEEDED".equals(result) && !"FAILED".equals(result)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "result = SUCCEEDED ou FAILED");
        }
        t.status = result;
        String webhookStatus = sendWebhook(t);
        return page("<p>Résultat : <b>" + result + "</b></p><p>Webhook envoyé à MS5 : " +
                HtmlUtils.htmlEscape(webhookStatus) + "</p>");
    }

    /** Envoie le webhook signé : en-tête X-Signature = hex(HMAC-SHA256(secret, corps)). */
    private String sendWebhook(SimTransaction t) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("eventId", "whk-" + UUID.randomUUID().toString().substring(0, 8));
            payload.put("providerReference", t.providerReference);
            payload.put("status", t.status);
            payload.put("amount", t.amount);
            payload.put("currency", t.currency);
            String json = mapper.writeValueAsString(payload);
            var response = http.post().uri(webhookUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Signature", WebhookSignatureVerifier.sign(secret, json))
                    .body(json)
                    .retrieve()
                    .toBodilessEntity();
            return "HTTP " + response.getStatusCode().value();
        } catch (Exception e) {
            log.warn("[SIMULATEUR] webhook non délivré : {}", e.getMessage());
            return "échec (" + e.getMessage() + ") — MS5 interrogera le statut plus tard";
        }
    }

    private SimTransaction get(String ref) {
        SimTransaction t = store.get(ref);
        if (t == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Transaction inconnue");
        }
        return t;
    }

    private static String page(String body) {
        return """
               <!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><title>Paiement sandbox</title>
               <style>body{font-family:sans-serif;max-width:420px;margin:60px auto;text-align:center}
               .warn{background:#fff3cd;padding:8px;border-radius:6px;font-size:13px}
               button{width:100%%;padding:12px;margin:6px 0;border:0;border-radius:6px;font-size:16px;cursor:pointer}
               .ok{background:#198754;color:#fff}.ko{background:#dc3545;color:#fff}</style></head><body>
               <h2>SmartPark — Paiement</h2>
               <p class="warn">Environnement SIMULÉ : aucun paiement réel, aucune carte demandée.</p>
               %s</body></html>
               """.formatted(body);
    }
}
