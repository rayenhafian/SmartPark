package com.smartpark.parking.dto;

import com.smartpark.parking.entity.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record HoldResponse(String holdId, String spotId, String spotNumber, LocalDateTime expiresAt,
                           BigDecimal amount, String currency, HoldStatus status) {

    public static HoldResponse from(SpotHold h) {
        return new HoldResponse(h.getId(), h.getSpot().getId(), h.getSpot().getSpotNumber(), h.getExpiresAt(),
                h.getAmount(), h.getCurrency(), h.getStatus());
    }
}
