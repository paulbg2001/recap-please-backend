package com.recapplease.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CheckinRulesTest {

    @ParameterizedTest
    @CsvSource({
        "20:00, 02:00, 19:59, false",
        "20:00, 02:00, 20:00, true",
        "20:00, 02:00, 01:59, true",
        "20:00, 02:00, 02:00, false",
        "20:00, 02:00, 03:00, false",
        "10:00, 18:00, 10:00, true",
        "10:00, 18:00, 18:00, false",
        ",,            04:00, true",
    })
    void openingHoursMayPassMidnight(LocalTime opensAt, LocalTime closesAt, LocalTime now, boolean open) {
        assertThat(CheckinRules.isOpen(opensAt, closesAt, now)).isEqualTo(open);
    }

    @Test
    void aFestivalDayRunsFromNoonToNoon() {
        LocalDate first = LocalDate.of(2026, 7, 8);
        assertThat(CheckinRules.festivalDay(LocalDateTime.parse("2026-07-09T11:59:59"))).isEqualTo(first);
        assertThat(CheckinRules.festivalDay(LocalDateTime.parse("2026-07-09T12:00:00"))).isEqualTo(first.plusDays(1));
    }

    @Test
    void theFanGetsAtMostThirtyMetersOfGpsError() {
        assertThat(CheckinRules.isClose(70, 40, 75)).isTrue();
        assertThat(CheckinRules.isClose(71, 40, 75)).isFalse();
        assertThat(CheckinRules.isClose(51, 40, 10)).isFalse();
        assertThat(CheckinRules.isAccurate(75)).isTrue();
        assertThat(CheckinRules.isAccurate(75.1)).isFalse();
    }

    @Test
    void theRateLimitSlidesAndIsPerKey() {
        RateLimiter limiter = new RateLimiter(2, Duration.ofMinutes(1));
        Instant start = Instant.parse("2026-07-08T18:00:00Z");

        assertThat(limiter.allow("a", start)).isTrue();
        assertThat(limiter.allow("a", start.plusSeconds(30))).isTrue();
        assertThat(limiter.allow("a", start.plusSeconds(59))).isFalse();
        assertThat(limiter.allow("b", start.plusSeconds(59))).isTrue();
        assertThat(limiter.allow("a", start.plusSeconds(60))).isTrue();
    }
}
