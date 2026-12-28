package com.smartpark.reservation.dto;

import java.time.LocalDateTime;

/** code = texte signé ; image = PNG en data URI, utilisable directement dans une balise img. */
public record QrCodeResponse(String reservationRef, String code, LocalDateTime generatedAt,
                             LocalDateTime validUntil, String image) {
}
