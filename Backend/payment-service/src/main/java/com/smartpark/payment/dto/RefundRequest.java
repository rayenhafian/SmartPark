package com.smartpark.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Demande de remboursement envoyée par MS4. amount absent = remboursement du reste à rembourser. */
public record RefundRequest(
        @DecimalMin(value = "0", inclusive = false, message = "doit être supérieur à 0") BigDecimal amount,
        @Size(max = 100) String reason) {
}
