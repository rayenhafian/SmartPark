package com.smartpark.gateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Partie 2 - Méthode 1 : routes STATIQUES déclarées en Java (sans Eureka).
 * Active seulement avec le profil "static" (SPRING_PROFILES_ACTIVE=static).
 * La Méthode 2 (fichier de propriétés) est dans application-static.yml.
 * Préfixe /static/... pour ne pas entrer en conflit avec les routes dynamiques.
 */
@Configuration
@Profile("static")
public class StaticRoutesConfig {

    @Bean
    public RouteLocator staticRoutes(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("user-service-statique-java", r -> r.path("/static/api/users/**", "/static/api/vehicles/**")
                        .filters(f -> f.stripPrefix(1))
                        .uri("http://localhost:8081"))
                .build();
    }
}
