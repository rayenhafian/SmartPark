package com.smartpark.reservation.client;

import com.smartpark.reservation.config.CorrelationIdFilter;
import feign.RequestInterceptor;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Chapitre 6 : l'identifiant de suivi de la requête est transmis aux autres services.
 * Chapitre 8 : JWT des appels OpenFeign.
 * - Requête HTTP en cours : le token du conducteur est recopié tel quel.
 * - Événement RabbitMQ ou tâche planifiée (aucun conducteur connecté) : token du compte de service.
 */
@Configuration
public class FeignConfig {

    @Bean
    RequestInterceptor correlationIdRelay() {
        return template -> {
            String id = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (id != null) {
                template.header(CorrelationIdFilter.HEADER, id);
            }
        };
    }

    @Bean
    RequestInterceptor bearerTokenRelay(ServiceTokenProvider serviceToken) {
        return template -> {
            String authorization = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
                    ? attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION) : null;
            template.header(HttpHeaders.AUTHORIZATION,
                    authorization != null ? authorization : "Bearer " + serviceToken.get());
        };
    }
}
