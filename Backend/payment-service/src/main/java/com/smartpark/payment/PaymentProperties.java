package com.smartpark.payment;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriétés "payment.*" de application.yml. */
@ConfigurationProperties(prefix = "payment")
public record PaymentProperties(Provider provider, Webhook webhook, Simulator simulator, Scheduler scheduler) {

    public record Provider(String baseUrl, Duration connectTimeout, Duration readTimeout) {}

    public record Webhook(String secret, String signatureHeader) {}

    /** publicUrl : adresse vue par le navigateur pour la page de paiement (en Docker, pas le nom interne du conteneur). */
    public record Simulator(boolean enabled, String webhookUrl, String publicUrl) {}

    public record Scheduler(Duration pollAfter, Duration expireAfter, int refundMaxAttempts, long fixedDelayMs) {}
}
