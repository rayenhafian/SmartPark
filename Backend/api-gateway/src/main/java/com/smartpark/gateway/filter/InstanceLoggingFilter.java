package com.smartpark.gateway.filter;

import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.ReactiveLoadBalancerClientFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Partie 3, question 2.b : affiche, pour chaque requête, l'instance Eureka choisie par le load balancer.
 * S'exécute juste APRÈS ReactiveLoadBalancerClientFilter, quand lb://user-service a été remplacé
 * par l'adresse réelle d'une instance (ex. http://localhost:8091/api/users/1).
 */
@Component
public class InstanceLoggingFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(InstanceLoggingFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        URI target = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);
        if (route != null && target != null && "lb".equals(route.getUri().getScheme())) {
            log.info("[LB] {} {} -> route={} -> instance {}:{}",
                    exchange.getRequest().getMethod(), exchange.getRequest().getURI().getPath(),
                    route.getId(), target.getHost(), target.getPort());
        }
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return ReactiveLoadBalancerClientFilter.LOAD_BALANCER_CLIENT_FILTER_ORDER + 1;
    }
}
