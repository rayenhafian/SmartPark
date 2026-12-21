package com.smartpark.payment.controller;

import com.smartpark.payment.PaymentProperties;
import com.smartpark.payment.service.WebhookService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Seul endpoint accessible au fournisseur. Pas de JWT : le corps BRUT est lu pour vérifier la signature HMAC
 * de l'en-tête X-Signature avant tout traitement.
 */
@RestController
public class WebhookController {

    private final WebhookService service;
    private final String signatureHeader;

    public WebhookController(WebhookService service, PaymentProperties props) {
        this.service = service;
        this.signatureHeader = props.webhook().signatureHeader();
    }

    @PostMapping(path = "/api/payments/webhook", consumes = "application/json")
    public Map<String, Object> receive(@RequestBody String rawBody, HttpServletRequest request) {
        boolean processed = service.handle(rawBody, request.getHeader(signatureHeader));
        return Map.of("received", true, "duplicate", !processed);
    }
}
