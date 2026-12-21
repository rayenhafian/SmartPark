package com.smartpark.payment.controller;

import com.smartpark.payment.dto.*;
import com.smartpark.payment.service.PaymentService;
import com.smartpark.payment.service.PaymentService.InitiationResult;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Endpoints de la section 5.5.3. Initiation et remboursement : appelés par MS4 (non routés par la Gateway). */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    /** Initier un paiement : 201 si créé, 200 si un paiement existe déjà pour cette reservationRef. */
    @PostMapping
    public ResponseEntity<InitiatePaymentResponse> initiate(@Valid @RequestBody InitiatePaymentRequest req) {
        InitiationResult r = service.initiate(req);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.response());
    }

    /** Demander le remboursement d'un paiement réussi (montant absent = reste à rembourser). */
    @PostMapping("/{paymentRef}/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    public RefundResponse refund(@PathVariable String paymentRef,
                                 @Valid @RequestBody(required = false) RefundRequest req) {
        return service.refund(paymentRef, req);
    }

    /** Historique des paiements du conducteur connecté (US10). */
    @GetMapping("/me")
    public Page<PaymentResponse> myPayments(Pageable pageable) {
        return service.myPayments(pageable);
    }

    @GetMapping("/{paymentRef}")
    public PaymentResponse get(@PathVariable String paymentRef) {
        return service.get(paymentRef);
    }

    @GetMapping("/{paymentRef}/invoice")
    public InvoiceResponse invoice(@PathVariable String paymentRef) {
        return service.invoice(paymentRef);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Page<PaymentResponse> list(Pageable pageable) {
        return service.list(pageable);
    }
}
