package com.smartpark.payment.config;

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
 * Chapitre 5 : contrat OpenAPI de MS5 (copié du modèle de MS1).
 * - Serveur "/" : depuis le Swagger de la Gateway (8085), "Try it out" passe par la Gateway
 *   (même origine, pas de problème CORS) ; depuis http://localhost:8084 il appelle MS5 directement.
 * - Schéma bearerAuth : bouton "Authorize" pour coller le JWT Keycloak.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI paymentServiceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("SmartPark - Payment Service (MS5)")
                        .version("0.0.1")
                        .description("Paiements des réservations, factures, remboursements et webhook du fournisseur "
                                + "(environnement sandbox). Publie PaymentSucceeded / PaymentFailed dans RabbitMQ. "
                                + "L'initiation (POST /api/payments) et les remboursements sont réservés à MS4 "
                                + "(OpenFeign) : ils ne passent pas par la Gateway, à tester sur http://localhost:8084. "
                                + "Le webhook n'utilise pas de JWT mais la signature HMAC X-Signature ; "
                                + "toutes les autres routes exigent un JWT Keycloak."))
                .servers(List.of(new Server().url("/").description("Origine courante (Gateway 8085 ou MS5 8084)")))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
