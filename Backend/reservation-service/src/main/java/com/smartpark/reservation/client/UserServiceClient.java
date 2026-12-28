package com.smartpark.reservation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** MS4 -> MS1 : valider le conducteur (doc 5.1.3). */
@FeignClient(name = "user-service", configuration = RetryOnceConfig.class,
        fallbackFactory = UserServiceFallback.class)
public interface UserServiceClient {

    @GetMapping("/api/users/keycloak/{keycloakId}/validation")
    DriverValidation validateDriver(@PathVariable("keycloakId") String keycloakId);

    record DriverValidation(Long userId, String keycloakId, boolean valid, boolean active) {}
}
