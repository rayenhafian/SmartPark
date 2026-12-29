package com.smartpark.parking;

import static org.assertj.core.api.Assertions.assertThat;

import com.smartpark.parking.entity.*;
import java.math.BigDecimal;
import java.time.*;
import org.junit.jupiter.api.Test;

/** Calculs sans base ni Spring. */
class TariffAndHoursTest {

    static final LocalDate MONDAY = LocalDate.of(2027, 1, 4);

    @Test
    void heureCommenceeDueEtPlafondParTranche() {
        Tariff t = new Tariff("STANDARD", new BigDecimal("3"), new BigDecimal("20"), null);
        assertThat(t.amount(Duration.ofMinutes(61))).isEqualByComparingTo("6");
        assertThat(t.amount(Duration.ofHours(10))).isEqualByComparingTo("20");
        assertThat(t.amount(Duration.ofHours(26))).isEqualByComparingTo("26");
        assertThat(t.getCurrency()).isEqualTo("TND");
    }

    @Test
    void horairesParJourEtPassageDeMinuit() {
        Parking p = new Parking();
        p.getOpeningHours().add(new OpeningHours(DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(23, 59), false));
        p.getOpeningHours().add(new OpeningHours(DayOfWeek.TUESDAY, LocalTime.MIN, LocalTime.of(12, 0), false));
        p.getOpeningHours().add(new OpeningHours(DayOfWeek.WEDNESDAY, null, null, true));
        assertThat(p.isOpenDuring(MONDAY.atTime(8, 0), MONDAY.plusDays(1).atStartOfDay())).isTrue();
        assertThat(p.isOpenDuring(MONDAY.atTime(20, 0), MONDAY.plusDays(1).atTime(12, 0))).isTrue();
        assertThat(p.isOpenDuring(MONDAY.atTime(7, 59), MONDAY.atTime(9, 0))).isFalse();
        assertThat(p.isOpenDuring(MONDAY.plusDays(1).atTime(11, 0), MONDAY.plusDays(1).atTime(13, 0))).isFalse();
        assertThat(p.isOpenDuring(MONDAY.plusDays(2).atTime(9, 0), MONDAY.plusDays(2).atTime(10, 0))).isFalse();
        assertThat(p.isOpenDuring(MONDAY.plusDays(3).atTime(9, 0), MONDAY.plusDays(3).atTime(10, 0))).isFalse();
    }
}
