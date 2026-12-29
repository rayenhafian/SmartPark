package com.smartpark.reservation;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Règles métier de la doc 5.4.2 (préfixe "reservation"). */
@ConfigurationProperties(prefix = "reservation")
public record ReservationProperties(Duration holdDuration, Duration maxDuration, Duration cancelBefore,
                                    String qrSecret) {
}
