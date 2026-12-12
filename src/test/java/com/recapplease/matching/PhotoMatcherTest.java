package com.recapplease.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.recapplease.lineup.Slot;
import com.recapplease.lineup.SlotView;
import com.recapplease.lineup.Stage;
import com.recapplease.lineup.StageType;
import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PhotoMatcherTest {

    static final ZoneId BUCHAREST = ZoneId.of("Europe/Bucharest");
    static final LocalDateTime NIGHT = LocalDateTime.of(2026, 7, 8, 0, 0);

    final Stage main = stage(1, "Main", 43.9505, 28.6365, 120);
    final Stage beach = stage(2, "Beach", 43.9483, 28.6385, 100);
    final Slot a = slot(10, "A", main, NIGHT.withHour(21), NIGHT.withHour(22));
    final Slot c = slot(11, "C", beach, NIGHT.withHour(21).withMinute(30), NIGHT.withHour(23));
    final PhotoMatcher matcher = new PhotoMatcher(List.of(a, c), BUCHAREST);

    @Test
    void gpsPicksTheStageThePhotoWasTakenAt() {
        PhotoMatch m = matcher.matchOne(photo("1", NIGHT.withHour(21).withMinute(45), 43.9484, 28.6386));

        assertThat(m.status()).isEqualTo(MatchStatus.MATCHED_GPS);
        assertThat(m.slot().artist()).isEqualTo("C");
        assertThat(m.distanceMeters()).isLessThan(20);
    }

    @Test
    void withoutGpsTwoOverlappingSetsAreAmbiguous() {
        PhotoMatch m = matcher.matchOne(photo("1", NIGHT.withHour(21).withMinute(45), null, null));

        assertThat(m.status()).isEqualTo(MatchStatus.AMBIGUOUS);
        assertThat(m.candidates()).extracting(SlotView::artist).containsExactlyInAnyOrder("A", "C");
    }

    @Test
    void withoutGpsASingleSetMatchesByTime() {
        PhotoMatch m = matcher.matchOne(photo("1", NIGHT.withHour(22).withMinute(40), null, null));

        assertThat(m.status()).isEqualTo(MatchStatus.MATCHED_TIME);
        assertThat(m.slot().artist()).isEqualTo("C");
    }

    @Test
    void gpsFarFromEveryStageIsNotAConcert() {
        // Sibiu, during set A
        PhotoMatch m = matcher.matchOne(photo("1", NIGHT.withHour(21).withMinute(10), 45.79, 24.15));

        assertThat(m.status()).isEqualTo(MatchStatus.AWAY_FROM_STAGES);
        assertThat(m.slot()).isNull();
    }

    @Test
    void graceWindowCoversArrivingEarly() {
        PhotoMatch m = matcher.matchOne(photo("1", NIGHT.withHour(20).withMinute(50), 43.9505, 28.6365));

        assertThat(m.status()).isEqualTo(MatchStatus.MATCHED_GPS);
        assertThat(m.slot().artist()).isEqualTo("A");
    }

    @Test
    void photosWithoutTimeOrOutsideTheProgramAreReported() {
        assertThat(matcher.matchOne(photo("1", null, 43.95, 28.63)).status()).isEqualTo(MatchStatus.NO_TIME);
        assertThat(matcher.matchOne(photo("2", NIGHT.withHour(15), null, null)).status())
                .isEqualTo(MatchStatus.NO_SET_AT_THAT_TIME);
    }

    @Test
    void photosOfOneSetBecomeOneConcertSpanningFirstToLastPhoto() {
        MatchResult result = matcher.match(List.of(
                photo("1", NIGHT.withHour(21).withMinute(5), 43.9505, 28.6365),
                photo("2", NIGHT.withHour(21).withMinute(50), 43.9505, 28.6365),
                photo("3", NIGHT.withHour(22).withMinute(30), 43.9483, 28.6385)));

        assertThat(result.concerts()).hasSize(2);
        assertThat(result.concerts().get(0).slot().artist()).isEqualTo("A");
        assertThat(result.concerts().get(0).photos()).isEqualTo(2);
        assertThat(result.concerts().get(0).minutes()).isEqualTo(45);
        assertThat(result.concerts().get(0).firstPhotoAt()).isEqualTo(NIGHT.withHour(21).withMinute(5));
        assertThat(result.concerts().get(0).lastPhotoAt()).isEqualTo(NIGHT.withHour(21).withMinute(50));
        assertThat(result.concerts().get(1).minutes()).isEqualTo(PhotoMatcher.MIN_CONCERT_MINUTES);
    }

    @Test
    void aVideoCountsForItsWholeDuration() {
        // A 35-minute video from 21:05, plus a photo at 21:20: the fan was at set A from 21:05 to 21:40
        MatchResult result = matcher.match(List.of(
                new PhotoPoint("v", NIGHT.withHour(21).withMinute(5), null, 43.9505, 28.6365, 35 * 60),
                photo("p", NIGHT.withHour(21).withMinute(20), 43.9505, 28.6365)));

        assertThat(result.concerts()).hasSize(1);
        assertThat(result.concerts().getFirst().photos()).isEqualTo(2);
        assertThat(result.concerts().getFirst().minutes()).isEqualTo(35);
        assertThat(result.concerts().getFirst().lastPhotoAt()).isEqualTo(NIGHT.withHour(21).withMinute(40));
    }

    @Test
    void aShortVideoStillCountsAsAConcert() {
        MatchResult result = matcher.match(List.of(
                new PhotoPoint("v", NIGHT.withHour(21).withMinute(5), null, 43.9505, 28.6365, 40)));

        assertThat(result.concerts().getFirst().minutes()).isEqualTo(PhotoMatcher.MIN_CONCERT_MINUTES);
    }

    @Test
    void phoneOnLondonTimeIsMovedToFestivalTime() {
        Slot late = slot(12, "Late", main, NIGHT.plusDays(1).withMinute(10), NIGHT.plusDays(1).withHour(1));
        PhotoMatcher lateMatcher = new PhotoMatcher(List.of(a, late), BUCHAREST);

        MatchResult result = lateMatcher.match(List.of(
                new PhotoPoint("1", NIGHT.withHour(22).withMinute(10), "+01:00", null, null)));

        assertThat(result.photos().getFirst().status()).isEqualTo(MatchStatus.MATCHED_TIME);
        assertThat(result.photos().getFirst().slot().artist()).isEqualTo("Late");
        assertThat(result.concerts().getFirst().firstPhotoAt()).isEqualTo(NIGHT.plusDays(1).withMinute(10));
    }

    @ParameterizedTest
    @ValueSource(strings = {"+03:00", "", "   :  ", "nonsense"})
    void festivalOffsetOrBrokenOffsetKeepsThePhoneTime(String offset) {
        LocalDateTime at = NIGHT.withHour(22).withMinute(40);

        assertThat(matcher.festivalTime(new PhotoPoint("1", at, offset, null, null))).isEqualTo(at);
    }

    @Test
    void sponsorZonesAreNeverASlotOrACandidate() {
        Stage zone = withId(new Stage("Tent", StageType.SPONSOR_ZONE, 43.9505, 28.6365, 500, "Acme"), 3);
        Slot activation = slot(13, "Activation", zone, NIGHT.withHour(20), NIGHT.withHour(23));
        PhotoMatcher withZone = new PhotoMatcher(List.of(activation, a), BUCHAREST);

        PhotoMatch gps = withZone.matchOne(photo("1", NIGHT.withHour(21).withMinute(30), 43.9505, 28.6365));
        PhotoMatch noGps = withZone.matchOne(photo("2", NIGHT.withHour(21).withMinute(30), null, null));
        PhotoMatch onlyZoneOpen = withZone.matchOne(photo("3", NIGHT.withHour(22).withMinute(40), 43.9505, 28.6365));

        assertThat(gps.slot().artist()).isEqualTo("A");
        assertThat(gps.candidates()).extracting(SlotView::artist).containsExactly("A");
        assertThat(noGps.status()).isEqualTo(MatchStatus.MATCHED_TIME);
        assertThat(noGps.candidates()).extracting(SlotView::artist).containsExactly("A");
        assertThat(onlyZoneOpen.status()).isEqualTo(MatchStatus.NO_SET_AT_THAT_TIME);
    }

    @Test
    void theFansChoicePutsAnAmbiguousPhotoAtThatSet() {
        List<PhotoPoint> photos = List.of(
                photo("gps", NIGHT.withHour(21).withMinute(35), 43.9483, 28.6385),
                photo("chosen", NIGHT.withHour(21).withMinute(58), null, null),
                photo("skipped", NIGHT.withHour(21).withMinute(45), null, null),
                photo("notACandidate", NIGHT.withHour(21).withMinute(45), null, null));
        List<PhotoMatch> matches = matcher.match(photos).photos();

        // The choice for "gps" must not override what GPS already decided
        List<Concert> concerts = matcher.concertsFrom(photos, matches,
                Map.of("chosen", 11L, "gps", 10L, "notACandidate", 99L));

        assertThat(concerts).singleElement().satisfies(concert -> {
            assertThat(concert.slot().artist()).isEqualTo("C");
            assertThat(concert.photos()).isEqualTo(2);
            assertThat(concert.minutes()).isEqualTo(23);
        });
    }

    @ParameterizedTest
    @CsvSource({"20:44, false", "20:45, true", "22:15, true", "22:16, false"})
    void graceWindowIsInclusiveOnBothEnds(LocalTime time, boolean playing) {
        PhotoMatch m = new PhotoMatcher(List.of(a), BUCHAREST).matchOne(photo("1", NIGHT.with(time), null, null));

        assertThat(m.status()).isEqualTo(playing ? MatchStatus.MATCHED_TIME : MatchStatus.NO_SET_AT_THAT_TIME);
    }

    @Test
    void backToBackSetsOnOneStageGoToTheOnePlaying() {
        Slot next = slot(14, "Next", main, NIGHT.withHour(22), NIGHT.withHour(23));
        PhotoMatch m = new PhotoMatcher(List.of(a, next), BUCHAREST)
                .matchOne(photo("1", NIGHT.withHour(22).withMinute(10), 43.9505, 28.6365));

        assertThat(m.slot().artist()).isEqualTo("Next");
        assertThat(m.candidates()).hasSize(2);
    }

    @Test
    void impossibleCoordinatesCountAsNoGps() {
        PhotoMatch m = matcher.matchOne(photo("1", NIGHT.withHour(22).withMinute(40), 943.9, 28.6));

        assertThat(m.status()).isEqualTo(MatchStatus.MATCHED_TIME);
    }

    private static PhotoPoint photo(String id, LocalDateTime takenAt, Double lat, Double lng) {
        return new PhotoPoint(id, takenAt, null, lat, lng);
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
