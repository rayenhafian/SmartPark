package com.smartpark.userservice.health;

import java.net.HttpURLConnection;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * HealthIndicator personnalisé (composant "keycloak" dans /actuator/health).
 * MS1 délègue l'authentification à Keycloak : sans lui, aucun JWT ne peut être vérifié.
 * Activé avec smartpark.health.keycloak.enabled=true (variable KEYCLOAK_HEALTH_ENABLED).
 */
@Component("keycloak")
@ConditionalOnProperty(name = "smartpark.health.keycloak.enabled", havingValue = "true")
public class KeycloakHealthIndicator implements HealthIndicator {

    private final String issuerUri;

    public KeycloakHealthIndicator(
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuerUri) {
        this.issuerUri = issuerUri;
    }

    @Override
    public Health health() {
        String url = issuerUri + "/.well-known/openid-configuration";
        try {
            HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
            c.setConnectTimeout(2000);
            c.setReadTimeout(2000);
            c.setRequestMethod("GET");
            int code = c.getResponseCode();
            c.disconnect();
            Health.Builder b = (code == 200) ? Health.up() : Health.down();
            return b.withDetail("issuer", issuerUri).withDetail("httpStatus", code).build();
        } catch (Exception e) {
            return Health.down()
                    .withDetail("issuer", issuerUri)
                    .withDetail("error", e.getClass().getSimpleName())
                    .build();
        }
    }
}
