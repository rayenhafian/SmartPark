package com.smartpark.reservation.controller;

import com.smartpark.reservation.dto.*;
import com.smartpark.reservation.entity.ReservationStatus;
import com.smartpark.reservation.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reservations")
@Tag(name = "Réservations", description = "Création, consultation, annulation et QR code des réservations")
public class ReservationController {

    private final ReservationService service;

    public ReservationController(ReservationService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Réserver une place et initier le paiement",
            description = "Vérifie le conducteur (MS1), bloque la place 10 minutes (MS3) et initie le paiement (MS5). "
                    + "Ouvrir ensuite checkoutUrl pour payer.")
    @ApiResponse(responseCode = "201", description = "Réservation créée (PENDING_PAYMENT)")
    @ApiResponse(responseCode = "400", description = "Période incohérente, date passée ou durée supérieure à 24 heures")
    @ApiResponse(responseCode = "401", description = "Token absent ou invalide")
    @ApiResponse(responseCode = "403", description = "Conducteur inexistant, invalide ou désactivé")
    @ApiResponse(responseCode = "404", description = "Parking introuvable")
    @ApiResponse(responseCode = "409", description = "Aucune place disponible")
    @ApiResponse(responseCode = "503", description = "MS1, MS3, MS5 ou la base est indisponible")
    public CreateReservationResponse create(@Valid @RequestBody CreateReservationRequest req) {
        return service.create(req);
    }

    @GetMapping("/me")
    @Operation(summary = "Historique des réservations du conducteur connecté")
    @ApiResponse(responseCode = "200", description = "Page de réservations")
    @ApiResponse(responseCode = "401", description = "Token absent ou invalide")
    public Page<ReservationResponse> mine(@RequestParam(required = false) ReservationStatus status,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.mine(status, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter une réservation")
    @ApiResponse(responseCode = "200", description = "Réservation trouvée")
    @ApiResponse(responseCode = "403", description = "Réservation d'un autre conducteur")
    @ApiResponse(responseCode = "404", description = "Réservation introuvable")
    public ReservationResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lister toutes les réservations (administrateur)")
    @ApiResponse(responseCode = "200", description = "Page de réservations")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    public Page<ReservationResponse> list(@RequestParam(required = false) ReservationStatus status,
            @ParameterObject @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.list(status, pageable);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Annuler une réservation",
            description = "CONFIRMED : au plus tard 1 heure avant le début, avec remboursement intégral.")
    @ApiResponse(responseCode = "200", description = "Réservation annulée")
    @ApiResponse(responseCode = "403", description = "Réservation d'un autre conducteur")
    @ApiResponse(responseCode = "404", description = "Réservation introuvable")
    @ApiResponse(responseCode = "409", description = "Annulation trop tardive ou statut final")
    public ReservationResponse cancel(@PathVariable Long id) {
        return service.cancel(id);
    }

    @GetMapping("/{id}/qrcode")
    @Operation(summary = "Obtenir le QR code d'une réservation confirmée")
    @ApiResponse(responseCode = "200", description = "Code signé et image PNG (data URI)")
    @ApiResponse(responseCode = "403", description = "Réservation d'un autre conducteur")
    @ApiResponse(responseCode = "404", description = "Réservation introuvable")
    @ApiResponse(responseCode = "409", description = "Réservation non confirmée")
    public QrCodeResponse qrCode(@PathVariable Long id) {
        return service.qrCode(id);
    }
}
