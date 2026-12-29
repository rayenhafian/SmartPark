package com.smartpark.parking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;

@Embeddable
public class Tariff {

    @Column(nullable = false, length = 50)
    private String label;

    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal pricePerHour;

    /** Montant maximal par tranche de 24 heures (optionnel). */
    @Column(precision = 10, scale = 3)
    private BigDecimal dailyMaxPrice;

    @Column(nullable = false, length = 3)
    private String currency = "TND";

    protected Tariff() {}

    public Tariff(String label, BigDecimal pricePerHour, BigDecimal dailyMaxPrice, String currency) {
        this.label = label;
        this.pricePerHour = pricePerHour;
        this.dailyMaxPrice = dailyMaxPrice;
        this.currency = currency == null ? "TND" : currency;
    }

    /** Toute heure commencée est due ; chaque tranche de 24 heures est plafonnée par dailyMaxPrice. */
    public BigDecimal amount(Duration duration) {
        long hours = (duration.toSeconds() + 3599) / 3600;
        BigDecimal total = price(24).multiply(BigDecimal.valueOf(hours / 24)).add(price(hours % 24));
        return total.setScale(3, RoundingMode.HALF_UP);
    }

    private BigDecimal price(long hours) {
        BigDecimal price = pricePerHour.multiply(BigDecimal.valueOf(hours));
        return dailyMaxPrice == null ? price : price.min(dailyMaxPrice);
    }

    public String getLabel() { return label; }
    public BigDecimal getPricePerHour() { return pricePerHour; }
    public BigDecimal getDailyMaxPrice() { return dailyMaxPrice; }
    public String getCurrency() { return currency; }
}
