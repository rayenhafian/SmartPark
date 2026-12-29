package com.smartpark.parking.controller;

import com.smartpark.parking.dto.*;
import com.smartpark.parking.entity.SpotStatus;
import com.smartpark.parking.service.ParkingService;
import com.smartpark.parking.service.SpotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/parkings")
@Tag(name = "Parkings", description = "Recherche, détails, disponibilité et administration des parkings")
public class ParkingController {

    private final ParkingService parkings;
    private final SpotService spots;

    public ParkingController(ParkingService parkings, SpotService spots) {
        this.parkings = parkings;
        this.spots = spots;
    }

    @GetMapping
    @Operation(summary = "Rechercher des parkings",
            description = "Par ville et/ou autour d'une position (lat, lng, radiusKm), triés par distance.")
    @ApiResponse(responseCode = "200", description = "Page de parkings")
    @ApiResponse(responseCode = "400", description = "Position ou pagination invalide")
    @ApiResponse(responseCode = "401", description = "Token absent ou invalide")
    public Page<ParkingResponse> search(@RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng, @RequestParam(defaultValue = "5") double radiusKm,
            @RequestParam(required = false) String city, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return parkings.search(lat, lng, radiusKm, city, page, size);
    }

    @GetMapping("/{parkingId}")
    @Operation(summary = "Consulter un parking : tarifs, horaires, capacité")
    @ApiResponse(responseCode = "200", description = "Parking trouvé")
    @ApiResponse(responseCode = "404", description = "Parking introuvable")
    public ParkingResponse get(@PathVariable String parkingId) {
        return parkings.get(parkingId);
    }

    @GetMapping("/{parkingId}/availability")
    @Operation(summary = "Nombre de places disponibles sur une période", description = "Sans dates : l'heure qui vient.")
    @ApiResponse(responseCode = "200", description = "Disponibilité et date de la dernière mesure")
    @ApiResponse(responseCode = "400", description = "Période incohérente ou passée")
    @ApiResponse(responseCode = "404", description = "Parking introuvable")
    public AvailabilityResponse availability(@PathVariable String parkingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return parkings.availability(parkingId, start, end);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Créer un parking (administrateur)")
    @ApiResponse(responseCode = "201", description = "Parking créé")
    @ApiResponse(responseCode = "400", description = "Champ manquant, tarif ou horaire invalide")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    @ApiResponse(responseCode = "409", description = "Nom déjà utilisé dans cette ville")
    public ParkingResponse create(@Valid @RequestBody ParkingRequest req) {
        return parkings.create(req);
    }

    @PutMapping("/{parkingId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Modifier un parking, ses tarifs et ses horaires (administrateur)")
    @ApiResponse(responseCode = "200", description = "Parking modifié")
    @ApiResponse(responseCode = "400", description = "Données invalides")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    @ApiResponse(responseCode = "404", description = "Parking introuvable")
    @ApiResponse(responseCode = "409", description = "Capacité inférieure au nombre de places, ou nom déjà utilisé")
    public ParkingResponse update(@PathVariable String parkingId, @Valid @RequestBody ParkingRequest req) {
        return parkings.update(parkingId, req);
    }

    @PatchMapping("/{parkingId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Activer ou désactiver un parking (administrateur)")
    @ApiResponse(responseCode = "200", description = "Statut modifié")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    @ApiResponse(responseCode = "404", description = "Parking introuvable")
    public ParkingResponse status(@PathVariable String parkingId, @Valid @RequestBody StatusRequest req) {
        return parkings.setActive(parkingId, req.active());
    }

    @GetMapping("/{parkingId}/spots")
    @Operation(summary = "Lister les places d'un parking")
    @ApiResponse(responseCode = "200", description = "Liste des places")
    @ApiResponse(responseCode = "404", description = "Parking introuvable")
    public List<SpotResponse> spots(@PathVariable String parkingId,
                                    @RequestParam(required = false) SpotStatus status) {
        return spots.list(parkingId, status);
    }

    @PostMapping("/{parkingId}/spots")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Ajouter une place (administrateur)")
    @ApiResponse(responseCode = "201", description = "Place ajoutée")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    @ApiResponse(responseCode = "404", description = "Parking introuvable")
    @ApiResponse(responseCode = "409", description = "Numéro déjà utilisé ou capacité atteinte")
    public SpotResponse addSpot(@PathVariable String parkingId, @Valid @RequestBody CreateSpotRequest req) {
        return spots.create(parkingId, req);
    }
}
