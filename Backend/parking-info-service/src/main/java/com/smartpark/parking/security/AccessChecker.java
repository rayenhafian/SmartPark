package com.smartpark.parking.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Règle de la doc : un conducteur ne libère que ses propres blocages (sub du JWT), sinon 403. */
@Component
public class AccessChecker {

    public String currentSub() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            return jwt.getSubject();
        }
        throw new AccessDeniedException("Non authentifié");
    }

    public boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    public void checkOwnerOrAdmin(String driverKeycloakId) {
        if (!isAdmin() && !currentSub().equals(driverKeycloakId)) {
            throw new AccessDeniedException("Accès interdit");
        }
    }
}
