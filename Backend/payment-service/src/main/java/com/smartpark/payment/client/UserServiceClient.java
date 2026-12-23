package com.smartpark.payment.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Chapitre 6 : client OpenFeign de MS1. "user-service" est le nom d'enregistrement dans Eureka :
 * aucune URL ni port en dur, le load balancer choisit une instance disponible.
 */
@FeignClient(name = "user-service")
public interface UserServiceClient {

    /** Endpoint de MS1 réservé aux appels entre services (doc 5.1.3). */
    @GetMapping("/api/users/keycloak/{keycloakId}/validation")
    DriverValidation validateDriver(@PathVariable("keycloakId") String keycloakId);

    /** Réponse de MS1 : valid = profil existant et actif. */
    record DriverValidation(Long userId, String keycloakId, boolean valid, boolean active) {}
}
