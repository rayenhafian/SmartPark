package com.smartpark.parking.controller;

import com.smartpark.parking.dto.OccupancyRequest;
import com.smartpark.parking.dto.OccupancyResponse;
import com.smartpark.parking.service.SensorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sensors")
@Tag(name = "Capteurs", description = "Mesures des capteurs IoT ou du simulateur")
public class SensorController {

    private final SensorService sensors;

    public SensorController(SensorService sensors) {
        this.sensors = sensors;
    }

    @PostMapping("/occupancy")
    @PreAuthorize("hasRole('SENSOR')")
    @Operation(summary = "Transmettre un changement d'occupation (compte de service SENSOR)",
            description = "Token client_credentials du client Keycloak smartpark-sensor. Un doublon retourne 200 sans effet.")
    @ApiResponse(responseCode = "200", description = "APPLIED, DUPLICATE ou IGNORED")
    @ApiResponse(responseCode = "400", description = "Données invalides ou mesure dans le futur")
    @ApiResponse(responseCode = "403", description = "Rôle SENSOR requis")
    @ApiResponse(responseCode = "404", description = "Place introuvable")
    public OccupancyResponse occupancy(@Valid @RequestBody OccupancyRequest req) {
        return sensors.process(req);
    }
}
