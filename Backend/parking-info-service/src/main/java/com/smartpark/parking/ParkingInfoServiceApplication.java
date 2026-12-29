package com.smartpark.parking;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ParkingInfoServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ParkingInfoServiceApplication.class, args);
    }

    /** Heure locale des parkings : un conteneur Docker est en UTC, les périodes sont en heure de Tunis. */
    @Bean
    Clock clock(@Value("${parking.timezone:Africa/Tunis}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
