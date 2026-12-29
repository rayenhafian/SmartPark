package com.smartpark.parking.controller;

import com.smartpark.parking.dto.HoldRequest;
import com.smartpark.parking.dto.HoldResponse;
import com.smartpark.parking.service.HoldService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Appelé seulement par MS4 (OpenFeign). La Gateway répond 404 sur ces chemins. */
@RestController
@RequestMapping("/api")
@Tag(name = "Blocages (interne)", description = "Appelés par MS4 via OpenFeign, non exposés par la Gateway")
public class HoldController {

    private final HoldService holds;

    public HoldController(HoldService holds) {
        this.holds = holds;
    }

    @PostMapping("/parkings/{parkingId}/holds")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @Operation(summary = "Vérifier la disponibilité et bloquer temporairement une place")
    @ApiResponse(responseCode = "201", description = "Place bloquée")
    @ApiResponse(responseCode = "200", description = "Demande répétée : même blocage")
    @ApiResponse(responseCode = "400", description = "Période invalide ou hors horaires d'ouverture")
    @ApiResponse(responseCode = "404", description = "Parking ou place introuvable")
    @ApiResponse(responseCode = "409", description = "Aucune place disponible ou parking désactivé")
    public ResponseEntity<HoldResponse> hold(@PathVariable String parkingId, @Valid @RequestBody HoldRequest req) {
        HoldService.Result result = holds.hold(parkingId, req);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.hold());
    }

    /** Un conducteur ne peut pas confirmer lui-même sans payer : MS4 utilise ici son compte de service (ADMIN). */
    @PostMapping("/holds/{holdId}/confirm")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Confirmer un blocage après le paiement")
    @ApiResponse(responseCode = "200", description = "Blocage confirmé")
    @ApiResponse(responseCode = "403", description = "Compte de service requis")
    @ApiResponse(responseCode = "404", description = "Blocage introuvable")
    @ApiResponse(responseCode = "409", description = "Blocage expiré")
    public HoldResponse confirm(@PathVariable String holdId) {
        return holds.confirm(holdId);
    }

    @DeleteMapping("/holds/{holdId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @Operation(summary = "Libérer une place (annulation, échec ou expiration)")
    @ApiResponse(responseCode = "204", description = "Place libérée")
    @ApiResponse(responseCode = "403", description = "Blocage d'un autre conducteur")
    @ApiResponse(responseCode = "404", description = "Blocage introuvable")
    public void release(@PathVariable String holdId) {
        holds.release(holdId);
    }
}
