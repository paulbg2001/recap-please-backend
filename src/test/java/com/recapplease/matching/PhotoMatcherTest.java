package com.recapplease.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.recapplease.lineup.Slot;
import com.recapplease.lineup.SlotView;
import com.recapplease.lineup.Stage;
import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class PhotoMatcherTest {

    static final LocalDateTime NIGHT = LocalDateTime.of(2026, 7, 8, 0, 0);

    final Stage main = stage(1, "Main", 43.9505, 28.6365, 120);
    final Stage beach = stage(2, "Beach", 43.9483, 28.6385, 100);
    final Slot a = slot(10, "A", main, NIGHT.withHour(21), NIGHT.withHour(22));
    final Slot c = slot(11, "C", beach, NIGHT.withHour(21).withMinute(30), NIGHT.withHour(23));
    final PhotoMatcher matcher = new PhotoMatcher(List.of(a, c));

    @Test
    void gpsPicksTheStageThePhotoWasTakenAt() {
        PhotoMatch m = matcher.matchOne(new PhotoPoint("1", NIGHT.withHour(21).withMinute(45), 43.9484, 28.6386));

        assertThat(m.status()).isEqualTo(MatchStatus.MATCHED_GPS);
        assertThat(m.slot().artist()).isEqualTo("C");
        assertThat(m.distanceMeters()).isLessThan(20);
    }

    @Test
    void withoutGpsTwoOverlappingSetsAreAmbiguous() {
        PhotoMatch m = matcher.matchOne(new PhotoPoint("1", NIGHT.withHour(21).withMinute(45), null, null));

        assertThat(m.status()).isEqualTo(MatchStatus.AMBIGUOUS);
        assertThat(m.candidates()).extracting(SlotView::artist).containsExactlyInAnyOrder("A", "C");
    }

    @Test
    void withoutGpsASingleSetMatchesByTime() {
        PhotoMatch m = matcher.matchOne(new PhotoPoint("1", NIGHT.withHour(22).withMinute(40), null, null));

        assertThat(m.status()).isEqualTo(MatchStatus.MATCHED_TIME);
        assertThat(m.slot().artist()).isEqualTo("C");
    }

    @Test
    void gpsFarFromEveryStageIsNotAConcert() {
        // Sibiu, during set A
        PhotoMatch m = matcher.matchOne(new PhotoPoint("1", NIGHT.withHour(21).withMinute(10), 45.79, 24.15));

        assertThat(m.status()).isEqualTo(MatchStatus.AWAY_FROM_STAGES);
        assertThat(m.slot()).isNull();
    }

    @Test
    void graceWindowCoversArrivingEarly() {
        PhotoMatch m = matcher.matchOne(new PhotoPoint("1", NIGHT.withHour(20).withMinute(50), 43.9505, 28.6365));

        assertThat(m.status()).isEqualTo(MatchStatus.MATCHED_GPS);
        assertThat(m.slot().artist()).isEqualTo("A");
    }

    @Test
    void photosWithoutTimeOrOutsideTheProgramAreReported() {
        assertThat(matcher.matchOne(new PhotoPoint("1", null, 43.95, 28.63)).status()).isEqualTo(MatchStatus.NO_TIME);
        assertThat(matcher.matchOne(new PhotoPoint("2", NIGHT.withHour(15), null, null)).status())
                .isEqualTo(MatchStatus.NO_SET_AT_THAT_TIME);
    }

    @Test
    void photosOfOneSetBecomeOneConcertSpanningFirstToLastPhoto() {
        MatchResult result = matcher.match(List.of(
                new PhotoPoint("1", NIGHT.withHour(21).withMinute(5), 43.9505, 28.6365),
                new PhotoPoint("2", NIGHT.withHour(21).withMinute(50), 43.9505, 28.6365),
                new PhotoPoint("3", NIGHT.withHour(22).withMinute(30), 43.9483, 28.6385)));

        assertThat(result.concerts()).hasSize(2);
        assertThat(result.concerts().get(0).slot().artist()).isEqualTo("A");
        assertThat(result.concerts().get(0).minutes()).isEqualTo(45);
        assertThat(result.concerts().get(1).minutes()).isEqualTo(PhotoMatcher.MIN_CONCERT_MINUTES);
    }

    private static Stage stage(long id, String name, double lat, double lng, int radius) {
        return withId(new Stage(name, lat, lng, radius), id);
    }

    private static Slot slot(long id, String artist, Stage stage, LocalDateTime from, LocalDateTime to) {
        return withId(new Slot(artist, stage, from, to), id);
    }

    private static <T> T withId(T entity, long id) {
        try {
            Field field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
            return entity;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
