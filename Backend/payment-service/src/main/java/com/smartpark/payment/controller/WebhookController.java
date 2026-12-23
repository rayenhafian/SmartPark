package com.smartpark.payment.controller;

import com.smartpark.payment.PaymentProperties;
import com.smartpark.payment.dto.WebhookPayload;
import com.smartpark.payment.service.WebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Webhook fournisseur", description = "Résultat des transactions envoyé par le fournisseur de paiement "
        + "(US17). Authentifié par signature HMAC, sans JWT.")
public class WebhookController {

    private final WebhookService service;
    private final String signatureHeader;

    public WebhookController(WebhookService service, PaymentProperties props) {
        this.service = service;
        this.signatureHeader = props.webhook().signatureHeader();
    }

    @PostMapping(path = "/api/payments/webhook", consumes = "application/json")
    @SecurityRequirements // pas de bearerAuth : la signature HMAC remplace le JWT
    @Operation(summary = "Recevoir le résultat d'une transaction (webhook signé)",
            description = "En-tête X-Signature = hex(HMAC-SHA256(secret, corps brut)), vérifié avant tout traitement. "
                    + "Un eventId déjà reçu est ignoré (duplicate = true). Un montant différent du montant attendu "
                    + "marque le paiement FAILED. Le résultat est publié dans RabbitMQ (PaymentSucceeded / PaymentFailed).",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = WebhookPayload.class))))
    @Parameter(name = "X-Signature", in = ParameterIn.HEADER, required = true,
            description = "Signature HMAC-SHA256 hexadécimale du corps (préfixe sha256= accepté)")
    @ApiResponse(responseCode = "200", description = "Webhook traité, ou doublon ignoré")
    @ApiResponse(responseCode = "400", description = "Webhook mal formé")
    @ApiResponse(responseCode = "401", description = "Signature absente ou invalide : aucun statut modifié")
    @ApiResponse(responseCode = "404", description = "providerReference inconnue")
    public Map<String, Object> receive(@RequestBody String rawBody, HttpServletRequest request) {
        boolean processed = service.handle(rawBody, request.getHeader(signatureHeader));
        return Map.of("received", true, "duplicate", !processed);
    }
}
