package com.smartpark.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * Chapitre 8 : la Gateway rejette toute requête /api/** sans JWT Keycloak valide (401),
 * AVANT d'appeler un microservice. Le token est ensuite transmis tel quel : chaque microservice
 * le vérifie à nouveau et applique ses propres règles de rôles (ADMIN, propriétaire du profil...).
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(ex -> ex
                        // Pré-requêtes CORS du navigateur (Angular) : jamais de token
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Santé et infos de la Gateway (dashboard Eureka)
                        .pathMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        // Portail Swagger unifié et contrats OpenAPI des microservices
                        .pathMatchers("/swagger-ui.html", "/swagger-ui/**", "/webjars/**",
                                "/v3/api-docs/**", "/*/v3/api-docs").permitAll()
                        // Webhook du fournisseur de paiement : pas de JWT, MS5 vérifie la signature HMAC
                        .pathMatchers(HttpMethod.POST, "/api/payments/webhook").permitAll()
                        .anyExchange().authenticated())
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
                .build();
    }
}
