package com.smartpark.payment;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Propriétés "payment.*" de application.yml. */
@ConfigurationProperties(prefix = "payment")
public record PaymentProperties(Provider provider, Webhook webhook, Simulator simulator, Scheduler scheduler) {

    public record Provider(String baseUrl, Duration connectTimeout, Duration readTimeout) {}

    public record Webhook(String secret, String signatureHeader) {}

    public record Simulator(boolean enabled, String webhookUrl) {}

    public record Scheduler(Duration pollAfter, Duration expireAfter, int refundMaxAttempts, long fixedDelayMs) {}
}
