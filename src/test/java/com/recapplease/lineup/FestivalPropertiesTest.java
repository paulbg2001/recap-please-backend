package com.recapplease.lineup;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FestivalPropertiesTest {

    final FestivalProperties festival = new FestivalProperties("Beach, Please!", 2026,
            LocalDate.of(2026, 7, 8), 5, ZoneId.of("Europe/Bucharest"));

    @ParameterizedTest
    @CsvSource({
        "2026-07-08T23:00, 1",
        "2026-07-09T05:00, 1",
        "2026-07-09T11:59, 1",
        "2026-07-09T12:00, 2",
        "2026-07-09T13:00, 2",
        "2026-07-13T02:00, 5",
    })
    void aNightRunsFromNoonToNoon(LocalDateTime time, int night) {
        assertThat(festival.nightOf(time)).isEqualTo(night);
    }

    @Test
    void timesOutsideTheFestivalStayWithinTheNights() {
        assertThat(festival.nightOf(LocalDateTime.of(2026, 7, 1, 20, 0))).isEqualTo(1);
        assertThat(festival.nightOf(LocalDateTime.of(2026, 7, 20, 20, 0))).isEqualTo(5);
    }

    @ParameterizedTest
    @CsvSource({
        "2026-07-08T11:59, false",
        "2026-07-08T12:00, true",
        "2026-07-13T11:59, true",
        "2026-07-13T12:00, false",
    })
    void theFestivalRunsFromTheFirstNoonToTheLast(LocalDateTime time, boolean during) {
        assertThat(festival.isDuring(time)).isEqualTo(during);
    }
}
