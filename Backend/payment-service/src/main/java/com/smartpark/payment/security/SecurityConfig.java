package com.smartpark.payment.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                    // Actuator (comme MS1) : lecture ouverte (dashboard Eureka, atelier), le reste réservé à ADMIN
                    .requestMatchers(HttpMethod.GET, "/actuator/health/**", "/actuator/info", "/actuator/metrics/**").permitAll()
                    .requestMatchers("/actuator/**").hasRole("ADMIN")
                    // Webhook : pas de JWT, authentifié par la signature HMAC du fournisseur (vérifiée dans le service)
                    .requestMatchers(HttpMethod.POST, "/api/payments/webhook").permitAll()
                    // Fournisseur simulé (sandbox), désactivable par PAYMENT_SIMULATOR_ENABLED=false
                    .requestMatchers("/sandbox/**").permitAll()
                    // Chapitre 5 : Swagger UI et contrat OpenAPI publics (lus aussi par le portail de la Gateway)
                    .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                    .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwtConverter())));
        return http.build();
    }

    /** Transforme realm_access.roles (Keycloak) en ROLE_XXX : ADMIN devient ROLE_ADMIN (comme MS1). */
    private Converter<Jwt, AbstractAuthenticationToken> jwtConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Object realmAccess = jwt.getClaim("realm_access");
            if (realmAccess instanceof Map<?, ?> map && map.get("roles") instanceof Collection<?> roles) {
                return roles.stream()
                        .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r.toString().toUpperCase()))
                        .toList();
            }
            return List.of();
        });
        return converter;
    }
}
