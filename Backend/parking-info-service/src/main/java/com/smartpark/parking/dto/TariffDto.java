package com.smartpark.parking.dto;

import com.smartpark.parking.entity.Tariff;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record TariffDto(
        @NotBlank @Size(max = 50) String label,
        @NotNull @Positive @Digits(integer = 7, fraction = 3) BigDecimal pricePerHour,
        @Positive @Digits(integer = 7, fraction = 3) BigDecimal dailyMaxPrice,
        @Pattern(regexp = "[A-Z]{3}", message = "code à 3 lettres, ex. TND") String currency) {

    static TariffDto from(Tariff t) {
        return new TariffDto(t.getLabel(), t.getPricePerHour(), t.getDailyMaxPrice(), t.getCurrency());
    }
}
