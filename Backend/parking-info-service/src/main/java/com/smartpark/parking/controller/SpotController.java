package com.smartpark.parking.controller;

import com.smartpark.parking.dto.SpotResponse;
import com.smartpark.parking.dto.UpdateSpotRequest;
import com.smartpark.parking.service.SpotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/spots")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Places", description = "Administration des places")
public class SpotController {

    private final SpotService spots;

    public SpotController(SpotService spots) {
        this.spots = spots;
    }

    @PutMapping("/{spotId}")
    @Operation(summary = "Modifier le type ou la mise hors service d'une place (administrateur)")
    @ApiResponse(responseCode = "200", description = "Place modifiée")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    @ApiResponse(responseCode = "404", description = "Place introuvable")
    public SpotResponse update(@PathVariable String spotId, @Valid @RequestBody UpdateSpotRequest req) {
        return spots.update(spotId, req);
    }

    @DeleteMapping("/{spotId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer une place sans blocage actif (administrateur)")
    @ApiResponse(responseCode = "204", description = "Place supprimée")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    @ApiResponse(responseCode = "404", description = "Place introuvable")
    @ApiResponse(responseCode = "409", description = "Place bloquée ou réservée")
    public void delete(@PathVariable String spotId) {
        spots.delete(spotId);
    }
}
