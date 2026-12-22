package com.smartpark.userservice.controller;

import com.smartpark.userservice.dto.*;
import com.smartpark.userservice.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@Tag(name = "Utilisateurs", description = "Profils des conducteurs liés à un compte Keycloak")
public class UserController {

    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un profil (après inscription Keycloak)")
    @ApiResponse(responseCode = "201", description = "Profil créé")
    @ApiResponse(responseCode = "400", description = "Données invalides")
    @ApiResponse(responseCode = "409", description = "Email ou keycloakId déjà utilisé")
    public UserProfileResponse create(@Valid @RequestBody UserProfileRequest req) {
        return service.create(req);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Lister les profils, paginé (administrateur)")
    @ApiResponse(responseCode = "200", description = "Page de profils")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    public Page<UserProfileResponse> list(Pageable pageable) {
        return service.list(pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un profil par son identifiant")
    @ApiResponse(responseCode = "200", description = "Profil trouvé")
    @ApiResponse(responseCode = "403", description = "Profil d'un autre utilisateur")
    @ApiResponse(responseCode = "404", description = "Profil introuvable")
    public UserProfileResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping("/keycloak/{keycloakId}")
    @Operation(summary = "Consulter un profil par son identifiant Keycloak")
    @ApiResponse(responseCode = "200", description = "Profil trouvé")
    @ApiResponse(responseCode = "404", description = "Profil introuvable")
    public UserProfileResponse getByKeycloakId(@PathVariable String keycloakId) {
        return service.getByKeycloakId(keycloakId);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier les informations du profil")
    @ApiResponse(responseCode = "200", description = "Profil modifié")
    @ApiResponse(responseCode = "404", description = "Profil introuvable")
    @ApiResponse(responseCode = "409", description = "Email déjà utilisé")
    public UserProfileResponse update(@PathVariable Long id, @Valid @RequestBody UserProfileRequest req) {
        return service.update(id, req);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Activer ou désactiver un profil (administrateur)")
    @ApiResponse(responseCode = "200", description = "Statut modifié")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    @ApiResponse(responseCode = "404", description = "Profil introuvable")
    public UserProfileResponse updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        return service.updateStatus(id, req.active());
    }

    /** Endpoint appelé par MS4 (OpenFeign) avant de créer une réservation. */
    @GetMapping("/keycloak/{keycloakId}/validation")
    @Operation(summary = "Indiquer si le conducteur peut réserver (appelé par MS4)")
    @ApiResponse(responseCode = "200", description = "Résultat de validation : valid, active")
    @ApiResponse(responseCode = "404", description = "Profil introuvable : MS4 refuse la réservation")
    public DriverValidationResponse validate(@PathVariable String keycloakId) {
        return service.validateDriver(keycloakId);
    }
}
