package com.smartpark.reservation.client;

import feign.Retryer;
import org.springframework.context.annotation.Bean;

/** Une seule nouvelle tentative (panne réseau), pour les appels idempotents. Sans @Configuration : propre à chaque client. */
public class RetryOnceConfig {

    @Bean
    Retryer retryer() {
        return new Retryer.Default(100, 500, 2); // 2 = nombre total de tentatives
    }
}
