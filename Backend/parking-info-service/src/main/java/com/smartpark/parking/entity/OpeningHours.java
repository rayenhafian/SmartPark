package com.smartpark.parking.entity;

import jakarta.persistence.*;
import java.time.DayOfWeek;
import java.time.LocalTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Horaires d'un jour. Fermeture à 23:59 = ouvert jusqu'à minuit, donc sans coupure avec le lendemain. */
@Embeddable
public class OpeningHours {

    private static final LocalTime END_OF_DAY = LocalTime.of(23, 59);

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private DayOfWeek dayOfWeek;

    private LocalTime openTime;

    private LocalTime closeTime;

    @Column(nullable = false)
    private boolean closed;

    protected OpeningHours() {}

    public OpeningHours(DayOfWeek dayOfWeek, LocalTime openTime, LocalTime closeTime, boolean closed) {
        this.dayOfWeek = dayOfWeek;
        this.openTime = openTime;
        this.closeTime = closeTime;
        this.closed = closed;
    }

    /** @param to fin dans la journée, ou null pour minuit */
    boolean covers(LocalTime from, LocalTime to) {
        if (closed || from.isBefore(openTime)) {
            return false;
        }
        return !closeTime.isBefore(END_OF_DAY) || to != null && !to.isAfter(closeTime);
    }

    public DayOfWeek getDayOfWeek() { return dayOfWeek; }
    public LocalTime getOpenTime() { return openTime; }
    public LocalTime getCloseTime() { return closeTime; }
    public boolean isClosed() { return closed; }
}
