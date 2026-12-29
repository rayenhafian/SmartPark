package com.smartpark.userservice.controller;

import com.smartpark.userservice.dto.VehicleRequest;
import com.smartpark.userservice.dto.VehicleResponse;
import com.smartpark.userservice.service.VehicleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@Tag(name = "Véhicules", description = "Véhicules enregistrés par les conducteurs")
public class VehicleController {

    private final VehicleService service;

    public VehicleController(VehicleService service) {
        this.service = service;
    }

    @PostMapping("/users/{userId}/vehicles")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter un véhicule à un utilisateur")
    @ApiResponse(responseCode = "201", description = "Véhicule ajouté")
    @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    @ApiResponse(responseCode = "409", description = "Plaque déjà enregistrée")
    public VehicleResponse add(@PathVariable Long userId, @Valid @RequestBody VehicleRequest req) {
        return service.add(userId, req);
    }

    @GetMapping("/users/{userId}/vehicles")
    @Operation(summary = "Consulter les véhicules d'un utilisateur")
    @ApiResponse(responseCode = "200", description = "Liste des véhicules")
    @ApiResponse(responseCode = "404", description = "Utilisateur introuvable")
    public List<VehicleResponse> listByUser(@PathVariable Long userId) {
        return service.listByUser(userId);
    }

    @GetMapping("/vehicles/{vehicleId}")
    @Operation(summary = "Consulter un véhicule")
    @ApiResponse(responseCode = "200", description = "Véhicule trouvé")
    @ApiResponse(responseCode = "404", description = "Véhicule introuvable")
    public VehicleResponse get(@PathVariable Long vehicleId) {
        return service.get(vehicleId);
    }

    @PutMapping("/vehicles/{vehicleId}")
    @Operation(summary = "Modifier un véhicule")
    @ApiResponse(responseCode = "200", description = "Véhicule modifié")
    @ApiResponse(responseCode = "404", description = "Véhicule introuvable")
    @ApiResponse(responseCode = "409", description = "Plaque déjà enregistrée")
    public VehicleResponse update(@PathVariable Long vehicleId, @Valid @RequestBody VehicleRequest req) {
        return service.update(vehicleId, req);
    }

    @DeleteMapping("/vehicles/{vehicleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un véhicule")
    @ApiResponse(responseCode = "204", description = "Véhicule supprimé")
    @ApiResponse(responseCode = "404", description = "Véhicule introuvable")
    public void delete(@PathVariable Long vehicleId) {
        service.delete(vehicleId);
    }
}
