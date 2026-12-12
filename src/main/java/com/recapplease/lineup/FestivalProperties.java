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
}
