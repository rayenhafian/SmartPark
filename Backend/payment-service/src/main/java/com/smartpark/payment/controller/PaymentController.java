package com.smartpark.payment.controller;

import com.smartpark.payment.dto.*;
import com.smartpark.payment.service.PaymentService;
import com.smartpark.payment.service.PaymentService.InitiationResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Endpoints de la section 5.5.3. Initiation et remboursement : appelés par MS4 (non routés par la Gateway). */
@RestController
@RequestMapping("/api/payments")
@Tag(name = "Paiements", description = "Paiements des réservations, historique, factures et remboursements. "
        + "Initiation et remboursement : réservés à MS4 (OpenFeign), non exposés par la Gateway.")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Initier un paiement pour une réservation (réservé à MS4)",
            description = "Appelé par MS4 via OpenFeign avec le token du conducteur, ou un compte de service Keycloak (rôle ADMIN). "
                    + "Non routé par la Gateway : à tester sur http://localhost:8084. "
                    + "Idempotent sur reservationRef : une demande répétée retourne le paiement existant (200).")
    @ApiResponse(responseCode = "201", description = "Paiement créé (PENDING) avec paymentRef et checkoutUrl")
    @ApiResponse(responseCode = "200", description = "Paiement déjà initié pour cette reservationRef")
    @ApiResponse(responseCode = "400", description = "Données invalides (montant <= 0, champ manquant)")
    @ApiResponse(responseCode = "401", description = "Token absent ou invalide")
    @ApiResponse(responseCode = "403", description = "Paiement au nom d'un autre conducteur")
    @ApiResponse(responseCode = "409", description = "reservationRef déjà utilisée avec un autre montant")
    @ApiResponse(responseCode = "503", description = "Fournisseur de paiement ou base indisponible (paiement FAILED)")
    public ResponseEntity<InitiatePaymentResponse> initiate(@Valid @RequestBody InitiatePaymentRequest req) {
        InitiationResult r = service.initiate(req);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.response());
    }

    @PostMapping("/{paymentRef}/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Demander le remboursement d'un paiement réussi (réservé à MS4)",
            description = "Appelé par MS4 via OpenFeign (annulation ou paiement tardif). Non routé par la Gateway. "
                    + "Corps optionnel : sans montant, le reste à rembourser est remboursé. "
                    + "Si le fournisseur est indisponible, le remboursement reste PENDING et est retenté.")
    @ApiResponse(responseCode = "201", description = "Remboursement créé (SUCCEEDED, ou PENDING s'il sera retenté)")
    @ApiResponse(responseCode = "400", description = "Montant invalide")
    @ApiResponse(responseCode = "401", description = "Token absent ou invalide")
    @ApiResponse(responseCode = "404", description = "Paiement introuvable")
    @ApiResponse(responseCode = "409", description = "Paiement non remboursable ou montant supérieur au reste payé")
    @ApiResponse(responseCode = "503", description = "Base indisponible")
    public RefundResponse refund(@PathVariable String paymentRef,
                                 @Valid @RequestBody(required = false) RefundRequest req) {
        return service.refund(paymentRef, req);
    }

    @GetMapping("/me")
    @Operation(summary = "Historique des paiements du conducteur connecté (paginé)")
    @ApiResponse(responseCode = "200", description = "Page des paiements du conducteur")
    @ApiResponse(responseCode = "401", description = "Token absent ou invalide")
    public Page<PaymentResponse> myPayments(@ParameterObject Pageable pageable) {
        return service.myPayments(pageable);
    }

    @GetMapping("/{paymentRef}")
    @Operation(summary = "Consulter un paiement et son statut")
    @ApiResponse(responseCode = "200", description = "Paiement trouvé")
    @ApiResponse(responseCode = "401", description = "Token absent ou invalide")
    @ApiResponse(responseCode = "403", description = "Paiement d'un autre conducteur")
    @ApiResponse(responseCode = "404", description = "Paiement introuvable")
    public PaymentResponse get(@PathVariable String paymentRef) {
        return service.get(paymentRef);
    }

    @GetMapping("/{paymentRef}/invoice")
    @Operation(summary = "Obtenir la facture d'un paiement réussi")
    @ApiResponse(responseCode = "200", description = "Facture")
    @ApiResponse(responseCode = "401", description = "Token absent ou invalide")
    @ApiResponse(responseCode = "403", description = "Paiement d'un autre conducteur")
    @ApiResponse(responseCode = "404", description = "Paiement introuvable")
    @ApiResponse(responseCode = "409", description = "Facture demandée avant un paiement réussi")
    public InvoiceResponse invoice(@PathVariable String paymentRef) {
        return service.invoice(paymentRef);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lister tous les paiements, paginé (administrateur)")
    @ApiResponse(responseCode = "200", description = "Page de paiements")
    @ApiResponse(responseCode = "401", description = "Token absent ou invalide")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    public Page<PaymentResponse> list(@ParameterObject Pageable pageable) {
        return service.list(pageable);
    }
}
