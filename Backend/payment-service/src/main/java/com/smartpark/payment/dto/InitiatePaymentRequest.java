package com.smartpark.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Demande d'initiation envoyée par MS4 (POST /api/payments). */
public record InitiatePaymentRequest(
        @NotBlank @Size(max = 36) String reservationRef,
        @NotBlank String driverKeycloakId,
        @NotNull @DecimalMin(value = "0", inclusive = false, message = "doit être supérieur à 0") BigDecimal amount,
        @NotBlank @Size(min = 3, max = 3) String currency) {
}
