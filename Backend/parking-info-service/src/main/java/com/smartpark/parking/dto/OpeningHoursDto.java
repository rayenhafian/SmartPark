package com.smartpark.parking.dto;

import com.smartpark.parking.entity.OpeningHours;
import jakarta.validation.constraints.NotNull;
import java.time.DayOfWeek;
import java.time.LocalTime;

public record OpeningHoursDto(@NotNull DayOfWeek dayOfWeek, LocalTime openTime, LocalTime closeTime, boolean closed) {

    static OpeningHoursDto from(OpeningHours h) {
        return new OpeningHoursDto(h.getDayOfWeek(), h.getOpenTime(), h.getCloseTime(), h.isClosed());
    }
}
