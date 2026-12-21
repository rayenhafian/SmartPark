package com.smartpark.payment.exception;

import java.time.LocalDateTime;

/** Même format d'erreur que MS1 (timestamp, status, error, message, path). */
public record ErrorResponse(LocalDateTime timestamp, int status, String error, String message, String path) {
}
