package com.smartpark.reservation.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartpark.reservation.exception.DependencyUnavailableException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Token "client credentials" Keycloak de MS4, gardé en mémoire jusqu'à 30 s avant son expiration.
 * En Docker, Keycloak est joint par http://keycloak:8080 mais l'émetteur (iss) attendu est localhost:8080 :
 * l'en-tête Host de l'issuer est envoyé pour que Keycloak signe le bon émetteur.
 */
@Component
public class ServiceTokenProvider {

    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(2)).build();
    private final ObjectMapper mapper;
    private final URI tokenUri;
    private final String issuerHost;
    private final String form;
    private String token;
    private Instant renewAt = Instant.MIN;

    public ServiceTokenProvider(ObjectMapper mapper,
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri:}") String jwkSetUri,
            @Value("${reservation.service-account.client-id}") String clientId,
            @Value("${reservation.service-account.client-secret}") String clientSecret) {
        this.mapper = mapper;
        String certs = jwkSetUri.isBlank() ? issuer + "/protocol/openid-connect/certs" : jwkSetUri;
        this.tokenUri = URI.create(certs.replaceAll("/certs$", "/token"));
        this.issuerHost = URI.create(issuer).getAuthority();
        this.form = "grant_type=client_credentials&client_id=" + encode(clientId)
                + "&client_secret=" + encode(clientSecret);
    }

    public synchronized String get() {
        if (Instant.now().isBefore(renewAt)) {
            return token;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(tokenUri).timeout(Duration.ofSeconds(5))
                    .header("Host", issuerHost)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form)).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("HTTP " + response.statusCode());
            }
            JsonNode json = mapper.readTree(response.body());
            token = json.path("access_token").asText();
            renewAt = Instant.now().plusSeconds(json.path("expires_in").asLong() - 30);
            return token;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DependencyUnavailableException("Keycloak : demande de token interrompue");
        } catch (Exception e) {
            throw new DependencyUnavailableException("Keycloak : token de service non obtenu (" + e.getMessage() + ")");
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
