package com.smartpark.payment.service;

import com.smartpark.payment.client.UserServiceClient;
import com.smartpark.payment.client.UserServiceClient.DriverValidation;
import com.smartpark.payment.exception.DependencyUnavailableException;
import com.smartpark.payment.security.AccessChecker;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Chapitre 6 : appel synchrone MS5 -> MS1 par OpenFeign avant d'initier un paiement.
 * Contrôle complémentaire (MS4 valide déjà le conducteur) : on ne paie jamais pour un compte désactivé.
 * Comme dans MS4 (doc 5.1.4), un conducteur n'est JAMAIS considéré valide par défaut si MS1 est en panne.
 */
@Component
public class DriverVerifier {

    private static final Logger log = LoggerFactory.getLogger(DriverVerifier.class);

    private final UserServiceClient users;
    private final AccessChecker access;
    private final boolean enabled;

    public DriverVerifier(UserServiceClient users, AccessChecker access,
                          @Value("${payment.driver-check.enabled:true}") boolean enabled) {
        this.users = users;
        this.access = access;
        this.enabled = enabled;
    }

    public void checkActive(String driverKeycloakId) {
        // Le token transmis doit être celui du conducteur : MS1 refuse la lecture du profil d'un autre.
        // Appel par ADMIN ou compte de service : MS4 a déjà validé le conducteur.
        if (!enabled || !access.isCurrentUser(driverKeycloakId)) {
            return;
        }
        DriverValidation result;
        try {
            result = users.validateDriver(driverKeycloakId);
        } catch (FeignException e) {
            if (e.status() == 404) {
                throw new AccessDeniedException("Conducteur inconnu");
            }
            if (e.status() == 401 || e.status() == 403) {
                throw new AccessDeniedException("Conducteur refusé par user-service");
            }
            log.warn("user-service injoignable (HTTP {}) : paiement refusé", e.status());
            throw new DependencyUnavailableException("Service utilisateur temporairement indisponible");
        }
        if (result == null || !result.valid()) {
            throw new AccessDeniedException("Conducteur invalide ou désactivé");
        }
        log.info("Conducteur {} validé par user-service (userId {})", driverKeycloakId, result.userId());
    }
}
