package com.recapplease.lineup;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("festival")
public record FestivalProperties(String name, int year, LocalDate firstDay, int nights, ZoneId zone) {

    /** A festival night runs from noon to the next noon, so sets after midnight stay with the evening. */
    private static final int NIGHT_STARTS_AT_HOUR = 12;

    /** Night 1..nights of a festival-local time; times outside the festival go to the first or last night. */
    public int nightOf(LocalDateTime t) {
        long night = ChronoUnit.DAYS.between(firstDay, t.minusHours(NIGHT_STARTS_AT_HOUR).toLocalDate()) + 1;
        return (int) Math.clamp(night, 1, nights);
    }

    /** False for photos from another time, which {@link #nightOf} would put in the first or last night. */
    public boolean isDuring(LocalDateTime t) {
        LocalDateTime start = firstDay.atTime(NIGHT_STARTS_AT_HOUR, 0);
        return !t.isBefore(start) && t.isBefore(start.plusDays(nights));
    }

    /** Seconds since the night began at noon: 01:30 is later in the night than 23:50. */
    public static int secondsIntoNight(LocalDateTime t) {
        return Math.floorMod(t.toLocalTime().toSecondOfDay() - NIGHT_STARTS_AT_HOUR * 3600, 24 * 3600);
    }
}
