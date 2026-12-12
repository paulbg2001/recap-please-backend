package com.recapplease.recap;

import static org.assertj.core.api.Assertions.assertThat;

import com.recapplease.lineup.FestivalProperties;
import com.recapplease.lineup.Slot;
import com.recapplease.lineup.SlotView;
import com.recapplease.lineup.Stage;
import com.recapplease.lineup.StageType;
import com.recapplease.matching.Concert;
import com.recapplease.recap.RecapCalculator.PlacedPhoto;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class RecapCalculatorTest {

    static final FestivalProperties FESTIVAL = new FestivalProperties("Beach, Please!", 2026,
            LocalDate.of(2026, 7, 8), 5, ZoneId.of("Europe/Bucharest"));

    final RecapCalculator calculator = new RecapCalculator(FESTIVAL);

    // Persona: each case also fits the later rules where possible, so the order is tested too

    @Test
    void nightOwlComesBeforeEverything() {
        // 3 of 5 photos after midnight; also 3 stages in one night
        List<PlacedPhoto> photos = photos("2026-07-08T21:00", "2026-07-08T22:00", "2026-07-09T00:00",
                "2026-07-09T03:00", "2026-07-09T05:59");
        List<Concert> concerts = List.of(concert("A", "Main", "2026-07-08T20:00", 90),
                concert("B", "Beach", "2026-07-08T22:00", 90), concert("C", "Club", "2026-07-09T01:00", 90));

        assertThat(calculator.persona(concerts, photos)).isEqualTo(new Recap.Persona(PersonaKey.NIGHT_OWL,
                "The Night Owl", "60% of your photos were taken after midnight. Daylight is a rumor to you."));
    }

    @Test
    void sixInTheMorningIsNotAfterMidnightAnymore() {
        assertThat(calculator.persona(List.of(concert("A", "Main", "2026-07-08T20:00", 90)),
                photos("2026-07-09T06:00")).key()).isNotEqualTo(PersonaKey.NIGHT_OWL);
    }

    @Test
    void stageHopperComesBeforeLoyalist() {
        // Three stages in night 1 (one set after midnight), but most minutes at Main
        List<Concert> concerts = List.of(concert("A", "Main", "2026-07-08T20:00", 300),
                concert("B", "Beach", "2026-07-08T22:00", 20), concert("C", "Club", "2026-07-09T01:00", 20));

        assertThat(calculator.persona(concerts, EVENING)).isEqualTo(new Recap.Persona(PersonaKey.STAGE_HOPPER,
                "The Stage Hopper", "3 stages in one night. You don't pick sides, you pick all of them."));
    }

    @Test
    void stageLoyalistComesBeforeFrontRow() {
        // Three stages, but over two nights
        List<Concert> concerts = List.of(concert("A", "Main", "2026-07-08T20:00", 180),
                concert("B", "Beach", "2026-07-08T22:00", 60), concert("C", "Club", "2026-07-09T20:00", 60));

        assertThat(calculator.persona(concerts, EVENING)).isEqualTo(new Recap.Persona(PersonaKey.STAGE_LOYALIST,
                "Main Loyalist", "60% of your time at Main. You found your spot and defended it."));
    }

    @Test
    void frontRowStaysLong() {
        List<Concert> concerts = List.of(concert("A", "Main", "2026-07-08T20:00", 60),
                concert("B", "Beach", "2026-07-08T22:00", 60));

        assertThat(calculator.persona(concerts, EVENING)).isEqualTo(new Recap.Persona(PersonaKey.FRONT_ROW,
                "The Front Row", "You don't do half sets. Average: 60 minutes per show."));
    }

    @Test
    void everyoneElseIsAnExplorer() {
        List<Concert> concerts = List.of(concert("A", "Main", "2026-07-08T20:00", 59),
                concert("B", "Beach", "2026-07-08T22:00", 60));

        assertThat(calculator.persona(concerts, EVENING)).isEqualTo(new Recap.Persona(PersonaKey.EXPLORER,
                "The Explorer", "2 sets, 2 stages. You came for everything."));
    }

    @Test
    void halfPastOneIsLaterThanTenToMidnight() {
        Recap.LatestPhoto latest = calculator.latestPhoto(
                photos("2026-07-09T01:30", "2026-07-08T23:50", "2026-07-10T23:55"));

        assertThat(latest.at()).isEqualTo("2026-07-09T01:30");
        assertThat(latest.night()).isEqualTo(1);
        assertThat(latest.artist()).isNull();
    }

    @Test
    void peakIsTheBusiestFiveMinutes() {
        SlotView slot = slot("A", "Main", "2026-07-09T00:00");
        SlotView other = slot("B", "Beach", "2026-07-09T00:00");
        List<PlacedPhoto> photos = List.of(
                new PlacedPhoto(at("2026-07-08T22:00"), other),
                new PlacedPhoto(at("2026-07-09T00:47"), slot), new PlacedPhoto(at("2026-07-09T00:43"), other),
                new PlacedPhoto(at("2026-07-09T00:44"), slot), new PlacedPhoto(at("2026-07-09T00:45"), slot),
                new PlacedPhoto(at("2026-07-09T00:46"), null), new PlacedPhoto(at("2026-07-09T00:46"), slot),
                // Exactly five minutes after the first one: outside its window
                new PlacedPhoto(at("2026-07-09T00:48"), slot));

        assertThat(RecapCalculator.peak(photos))
                .isEqualTo(new Recap.Peak(at("2026-07-09T00:43"), 6, "A", "Main"));
    }

    @Test
    void quizSumsAnArtistOverAllSetsAndIsStable() {
        List<Concert> concerts = List.of(concert("A", "Main", "2026-07-08T20:00", 100),
                concert("B", "Main", "2026-07-08T23:00", 70), concert("B", "Main", "2026-07-10T23:00", 60),
                concert("C", "Club", "2026-07-11T20:00", 50), concert("D", "Club", "2026-07-11T22:00", 20));

        Recap.Quiz quiz = calculator.quiz("abcd1234", concerts, List.of());

        assertThat(quiz.answer()).isEqualTo("B");
        assertThat(quiz.minutes()).isEqualTo(130);
        assertThat(quiz.nights()).isEqualTo(2);
        assertThat(quiz.options()).containsExactlyInAnyOrder("B", "A", "C");
        assertThat(calculator.quiz("abcd1234", concerts, List.of())).isEqualTo(quiz);
        // Different recaps get different orders
        assertThat(IntStream.range(0, 50).mapToObj(i -> calculator.quiz("id" + i, concerts, List.of()).options()))
                .doesNotContainNull().satisfies(all -> assertThat(all.stream().distinct().count()).isGreaterThan(1));
    }

    @Test
    void quizFillsUpWithTheLongestSetsTheFanMissed() {
        Stage main = new Stage("Main", 43.95, 28.63, 100);
        Stage zone = new Stage("Tent", StageType.SPONSOR_ZONE, 43.95, 28.63, 100, "Acme");
        LocalDateTime start = at("2026-07-08T20:00");
        List<Slot> program = List.of(
                new Slot("Short", main, start, start.plusMinutes(30)),
                new Slot("A", main, start, start.plusMinutes(200)),
                new Slot("Long", main, start, start.plusMinutes(120)),
                new Slot("Activation", zone, start, start.plusMinutes(600)),
                new Slot("Longer", main, start, start.plusMinutes(150)));

        Recap.Quiz quiz = calculator.quiz("abcd1234", List.of(concert("A", "Main", "2026-07-08T20:00", 40)), program);

        assertThat(quiz.options()).containsExactlyInAnyOrder("A", "Longer", "Long");
    }

    @Test
    void crowdIsAssumedUntilTwentyRecaps() {
        Recap.Crowd assumed = new Recap.Crowd(14, 9, 85);
        assertThat(RecapCalculator.crowd(14, List.of())).isEqualTo(assumed);
        assertThat(RecapCalculator.crowd(14, Collections.nCopies(19, 1))).isEqualTo(assumed);

        assertThat(RecapCalculator.crowd(14, Collections.nCopies(20, 1))).isEqualTo(new Recap.Crowd(14, 1, 100));
        List<Integer> twentyFive = Stream.concat(Collections.nCopies(10, 4).stream(),
                Collections.nCopies(15, 14).stream()).toList();
        // Equal is not fewer
        assertThat(RecapCalculator.crowd(14, twentyFive)).isEqualTo(new Recap.Crowd(14, 10, 40));
    }

    static final List<PlacedPhoto> EVENING = photos("2026-07-08T21:00");

    private static List<PlacedPhoto> photos(String... times) {
        return Stream.of(times).map(t -> new PlacedPhoto(at(t), null)).toList();
    }

    private static Concert concert(String artist, String stage, String startsAt, int minutes) {
        return new Concert(slot(artist, stage, startsAt), 2, minutes, at(startsAt), at(startsAt).plusMinutes(minutes));
    }

    private static SlotView slot(String artist, String stage, String startsAt) {
        return new SlotView((long) (artist + startsAt).hashCode(), artist, stage, at(startsAt),
                at(startsAt).plusHours(2), null);
    }

    private static LocalDateTime at(String time) {
        return LocalDateTime.parse(time);
    }
}
