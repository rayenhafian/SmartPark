package com.smartpark.userservice.config;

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
 * Chapitre 5 : contrat OpenAPI de MS1.
 * - Serveur "/" : depuis le Swagger de la Gateway (8085), "Try it out" passe par la Gateway
 *   (même origine, pas de problème CORS) ; depuis http://localhost:8081 il appelle MS1 directement.
 * - Schéma bearerAuth : bouton "Authorize" pour coller le JWT Keycloak.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI userServiceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("SmartPark - User Service (MS1)")
                        .version("0.0.1")
                        .description("Profils conducteurs, véhicules et validation du conducteur pour MS4. "
                                + "Toutes les routes exigent un JWT Keycloak."))
                .servers(List.of(new Server().url("/").description("Origine courante (Gateway 8085 ou MS1 8081)")))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
