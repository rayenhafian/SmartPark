package com.smartpark.reservation;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableFeignClients
@EnableScheduling
@ConfigurationPropertiesScan
public class ReservationServiceApplication {

    static {
        // Autorise l'en-tête Host dans ServiceTokenProvider (à fixer avant le premier appel HTTP)
        System.setProperty("jdk.httpclient.allowRestrictedHeaders", "host");
    }

    public static void main(String[] args) {
        SpringApplication.run(ReservationServiceApplication.class, args);
    }

    /** Heure locale des parkings : un conteneur Docker est en UTC, les réservations sont en heure de Tunis. */
    @Bean
    Clock clock(@Value("${reservation.timezone:Africa/Tunis}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
