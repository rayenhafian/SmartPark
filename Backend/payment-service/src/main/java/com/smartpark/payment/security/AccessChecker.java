package com.smartpark.payment.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Règle de la doc : un conducteur n'accède qu'à ses propres paiements (sub du JWT = driverKeycloakId), sinon 403.
 * ADMIN voit tout. SERVICE = compte de service Keycloak (ex. tâche planifiée de MS4 qui demande un remboursement
 * sans token conducteur).
 */
@Component
public class AccessChecker {

    public String currentSub() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            return jwt.getSubject();
        }
        throw new AccessDeniedException("Non authentifié");
    }

    public boolean hasRole(String role) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }

    public boolean isAdmin() {
        return hasRole("ADMIN");
    }

    /** Consultation : propriétaire ou ADMIN. */
    public void checkOwnerOrAdmin(String driverKeycloakId) {
        if (!isAdmin() && !currentSub().equals(driverKeycloakId)) {
            throw new AccessDeniedException("Accès interdit");
        }
    }

    /** Appels de MS4 : token du conducteur transmis par OpenFeign, ou compte de service. */
    public void checkOwnerAdminOrService(String driverKeycloakId) {
        if (!isAdmin() && !hasRole("SERVICE") && !currentSub().equals(driverKeycloakId)) {
            throw new AccessDeniedException("Accès interdit");
        }
    }

    /** true si l'appelant est ce conducteur lui-même (sans lever d'exception). */
    public boolean isCurrentUser(String driverKeycloakId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof Jwt jwt && jwt.getSubject().equals(driverKeycloakId);
    }
}
