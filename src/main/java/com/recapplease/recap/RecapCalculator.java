package com.recapplease.recap;

import com.recapplease.lineup.FestivalProperties;
import com.recapplease.lineup.Slot;
import com.recapplease.lineup.SlotView;
import com.recapplease.lineup.StageType;
import com.recapplease.matching.Concert;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

/** Turns placed photos and concerts into the numbers and lines of the recap. */
final class RecapCalculator {

    /** A photo taken at the festival, on the festival clock. slot is null when no set was matched. */
    record PlacedPhoto(LocalDateTime at, SlotView slot) {

        String artist() {
            return slot == null ? null : slot.artist();
        }

        String stage() {
            return slot == null ? null : slot.stage();
        }
    }

    /** Photos this close together are one burst: the moment the fan couldn't put the phone down. */
    static final Duration PEAK_WINDOW = Duration.ofMinutes(5);
    /** Share of photos or minutes that makes a habit (Night Owl, Stage Loyalist). */
    static final int HABIT_PERCENT = 60;
    /** After midnight ends here: later photos are the next morning. */
    static final int MORNING_HOUR = 6;
    static final int HOPPER_STAGES = 3;
    static final int FRONT_ROW_MINUTES = 60;
    static final int QUIZ_OPTIONS = 3;

    /** Below this many saved recaps the real average says nothing yet. */
    static final int MIN_CROWD = 20;
    /** Sets per fan, assumed until there are enough recaps. */
    static final List<Integer> ASSUMED_CROWD = List.of(2, 4, 5, 6, 7, 8, 9, 9, 10, 11, 12, 14, 16);

    private final FestivalProperties festival;

    RecapCalculator(FestivalProperties festival) {
        this.festival = festival;
    }

    /** Minutes per stage, most first. */
    static Map<String, Integer> minutesByStage(List<Concert> concerts) {
        return mostFirst(concerts.stream()
                .collect(Collectors.groupingBy(c -> c.slot().stage(), LinkedHashMap::new,
                        Collectors.summingInt(Concert::minutes))));
    }

    /** The photo taken latest into its night, over all nights. */
    Recap.LatestPhoto latestPhoto(List<PlacedPhoto> photos) {
        PlacedPhoto latest = photos.stream()
                .max(Comparator.comparingInt(p -> FestivalProperties.secondsIntoNight(p.at())))
                .orElseThrow();
        return new Recap.LatestPhoto(latest.at(), festival.nightOf(latest.at()), latest.artist(), latest.stage());
    }

    /** The window with the most photos (the first one on a tie), starting at its first photo. */
    static Recap.Peak peak(List<PlacedPhoto> photos) {
        List<PlacedPhoto> best = List.of();
        for (PlacedPhoto first : photos.stream().sorted(Comparator.comparing(PlacedPhoto::at)).toList()) {
            LocalDateTime end = first.at().plus(PEAK_WINDOW);
            List<PlacedPhoto> window = photos.stream()
                    .filter(p -> !p.at().isBefore(first.at()) && p.at().isBefore(end))
                    .sorted(Comparator.comparing(PlacedPhoto::at))
                    .toList();
            if (window.size() > best.size()) {
                best = window;
            }
        }
        Map<SlotView, Integer> photosBySlot = mostFirst(best.stream().map(PlacedPhoto::slot).filter(Objects::nonNull)
                .collect(Collectors.groupingBy(s -> s, LinkedHashMap::new, Collectors.summingInt(s -> 1))));
        SlotView slot = photosBySlot.isEmpty() ? null : photosBySlot.keySet().iterator().next();
        PlacedPhoto start = new PlacedPhoto(best.getFirst().at(), slot);
        return new Recap.Peak(start.at(), best.size(), start.artist(), start.stage());
    }

    /** The first rule that fits wins; the order is part of the product. */
    Recap.Persona persona(List<Concert> concerts, List<PlacedPhoto> photos) {
        int afterMidnight = (int) photos.stream().filter(p -> p.at().getHour() < MORNING_HOUR).count();
        if (isHabit(afterMidnight, photos.size())) {
            return new Recap.Persona(PersonaKey.NIGHT_OWL, "The Night Owl",
                    percent(afterMidnight, photos.size())
                            + "% of your photos were taken after midnight. Daylight is a rumor to you.");
        }

        int stagesInOneNight = concerts.stream()
                .collect(Collectors.groupingBy(this::nightOf,
                        Collectors.mapping(c -> c.slot().stage(), Collectors.toSet())))
                .values().stream().mapToInt(Set::size).max().orElse(0);
        if (stagesInOneNight >= HOPPER_STAGES) {
            return new Recap.Persona(PersonaKey.STAGE_HOPPER, "The Stage Hopper",
                    stagesInOneNight + " stages in one night. You don't pick sides, you pick all of them.");
        }

        Map<String, Integer> byStage = minutesByStage(concerts);
        int totalMinutes = concerts.stream().mapToInt(Concert::minutes).sum();
        Map.Entry<String, Integer> favorite = byStage.entrySet().iterator().next();
        if (isHabit(favorite.getValue(), totalMinutes)) {
            return new Recap.Persona(PersonaKey.STAGE_LOYALIST, favorite.getKey() + " Loyalist",
                    percent(favorite.getValue(), totalMinutes) + "% of your time at " + favorite.getKey()
                            + ". You found your spot and defended it.");
        }

        if (totalMinutes >= FRONT_ROW_MINUTES * concerts.size()) {
            return new Recap.Persona(PersonaKey.FRONT_ROW, "The Front Row",
                    "You don't do half sets. Average: " + Math.round((double) totalMinutes / concerts.size())
                            + " minutes per show.");
        }
        return new Recap.Persona(PersonaKey.EXPLORER, "The Explorer",
                concerts.size() + " sets, " + byStage.size() + " stages. You came for everything.");
    }

    /** "Who did you see the most?" Wrong options: artists seen less, then the longest sets the fan missed. */
    Recap.Quiz quiz(String recapId, List<Concert> concerts, List<Slot> program) {
        Map<String, Integer> minutesByArtist = mostFirst(concerts.stream()
                .collect(Collectors.groupingBy(c -> c.slot().artist(), LinkedHashMap::new,
                        Collectors.summingInt(Concert::minutes))));
        String answer = minutesByArtist.keySet().iterator().next();
        int nights = (int) concerts.stream().filter(c -> c.slot().artist().equals(answer))
                .map(this::nightOf).distinct().count();

        Set<String> artists = new LinkedHashSet<>(minutesByArtist.keySet());
        program.stream()
                .filter(s -> s.getStage().getType() == StageType.STAGE)
                .sorted(Comparator.comparing((Slot s) -> Duration.between(s.getStartsAt(), s.getEndsAt())).reversed()
                        .thenComparing(Slot::getStartsAt).thenComparing(Slot::getArtist))
                .forEach(s -> artists.add(s.getArtist()));
        List<String> options = new ArrayList<>(artists.stream().limit(QUIZ_OPTIONS).toList());
        // Seeded by the recap: the same order however many times it is computed
        Collections.shuffle(options, new Random(recapId.hashCode()));
        return new Recap.Quiz(answer, minutesByArtist.get(answer), nights, List.copyOf(options));
    }

    /** @param savedSets sets per fan in the recaps saved so far, without this one */
    static Recap.Crowd crowd(int yourSets, List<Integer> savedSets) {
        List<Integer> crowd = savedSets.size() < MIN_CROWD ? ASSUMED_CROWD : savedSets;
        int average = (int) Math.round(crowd.stream().mapToInt(Integer::intValue).average().orElseThrow());
        int fewer = (int) crowd.stream().filter(sets -> sets < yourSets).count();
        return new Recap.Crowd(yourSets, average, percent(fewer, crowd.size()));
    }

    private int nightOf(Concert concert) {
        return festival.nightOf(concert.slot().startsAt());
    }

    private static boolean isHabit(int part, int whole) {
        return part * 100 >= HABIT_PERCENT * whole;
    }

    private static int percent(int part, int whole) {
        return (int) Math.round(100.0 * part / whole);
    }

    /** Keeps the original order between equal values. */
    private static <K> Map<K, Integer> mostFirst(Map<K, Integer> counts) {
        Map<K, Integer> sorted = new LinkedHashMap<>();
        counts.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        return sorted;
    }
}
