package com.smartpark.reservation.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chapitre 5 : contrat OpenAPI de MS4.
 * - Serveur "/" : depuis le Swagger de la Gateway (8085), "Try it out" passe par la Gateway
 *   (même origine, pas de problème CORS) ; depuis http://localhost:8083 il appelle MS4 directement.
 * - Schéma bearerAuth : bouton "Authorize" pour coller le JWT Keycloak.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI reservationServiceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("SmartPark - Reservation Service (MS4)")
                        .version("0.0.1")
                        .description("Cycle de vie des réservations : création, paiement, QR code, annulation, historique. "
                                + "Toutes les routes exigent un JWT Keycloak."))
                .servers(List.of(new Server().url("/").description("Origine courante (Gateway 8085 ou MS4 8083)")))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
