package com.smartpark.payment.dto;

import java.math.BigDecimal;

/** Corps du webhook envoyé par le fournisseur (doc 5.5.3). status : SUCCEEDED ou FAILED. */
public record WebhookPayload(String eventId, String providerReference, String status,
                             BigDecimal amount, String currency) {
}
