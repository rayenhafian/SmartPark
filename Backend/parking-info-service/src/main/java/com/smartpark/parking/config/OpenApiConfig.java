package com.smartpark.parking.config;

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
 * Chapitre 5 : contrat OpenAPI de MS3.
 * - Serveur "/" : depuis le Swagger de la Gateway (8085), "Try it out" passe par la Gateway
 *   (même origine, pas de problème CORS) ; depuis http://localhost:8082 il appelle MS3 directement.
 * - Schéma bearerAuth : bouton "Authorize" pour coller le JWT Keycloak.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI parkingInfoServiceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("SmartPark - Parking Information Service (MS3)")
                        .version("0.0.1")
                        .description("Parkings, tarifs, horaires, places, disponibilité, capteurs et blocages de places. "
                                + "Toutes les routes exigent un JWT Keycloak."))
                .servers(List.of(new Server().url("/").description("Origine courante (Gateway 8085 ou MS3 8082)")))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
