package com.smartpark.gateway.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.context.annotation.Configuration;

/**
 * Partie 3, question 3 : stratégie Random appliquée UNIQUEMENT à user-service.
 * Les autres services gardent la stratégie par défaut.
 *
 * Activée avec smartpark.loadbalancer.user-service-random=true (variable USER_SERVICE_RANDOM=true).
 *
 * Attention (piège classique) : la classe passée dans "configuration" ne doit PAS porter @Configuration,
 * sinon Spring la charge dans le contexte principal et Random s'appliquerait à TOUS les services.
 */
@Configuration
@ConditionalOnProperty(name = "smartpark.loadbalancer.user-service-random", havingValue = "true")
@LoadBalancerClient(name = "user-service", configuration = UserServiceRandomLoadBalancerConfig.class)
public class LoadBalancerConfig {
}
