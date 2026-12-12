package com.recapplease.recap;

import com.recapplease.lineup.FestivalProperties;
import com.recapplease.lineup.Slot;
import com.recapplease.lineup.Stage;
import com.recapplease.lineup.StageType;
import com.recapplease.matching.MatchStatus;
import com.recapplease.matching.PhotoMatcher;
import com.recapplease.matching.PhotoPoint;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

/**
 * Invents fans who walk the real program and take photos. Everything about a fan comes from the seed
 * and the fan's index, so the same seed always gives the same fans.
 */
final class SimulatedFans {

    record Event(RecapEventType type, LocalDateTime at) {
    }

    /** zoneVisits: how many sponsor zones the fan went through. */
    record Fan(CreateRecapRequest request, LocalDateTime createdAt, List<Event> events, int zoneVisits) {
    }

    /** One set the fan watches, until it ends or their next one starts. */
    private record Stay(Slot slot, LocalDateTime from, LocalDateTime to) {
    }

    private enum Profile {
        /** Mostly at one stage. */
        LOYAL,
        /** A different stage every time. */
        HOPPER,
        /** There until the last set of the night. */
        TILL_MORNING
    }

    /** Out of 100 fans, how many come for 1, 2, 3... nights. */
    private static final int[] NIGHTS_WEIGHTS = {10, 35, 32, 15, 8};
    /** Out of 100 nights, how many have 2, 3, 4... sets: with the nights above, 8 to 10 sets per fan. */
    private static final int[] SETS_WEIGHTS = {15, 40, 33, 12};
    private static final int LOYAL_PERCENT = 60;
    private static final int HOPPER_PERCENT = 25;
    private static final int GPS_PERCENT = 80;
    private static final int ZONE_PERCENT = 10;
    private static final int SHARE_PERCENT = 40;
    private static final int SHARE_VISITED_PERCENT = 30;
    private static final int TICKETS_PERCENT = 15;

    private static final int MAX_PHOTOS_PER_SET = 8;
    private static final int MAX_ZONE_PHOTOS = 3;
    private static final int MAX_LINK_VISITS = 5;
    /** GPS noise, up to this far from the center of the stage. */
    private static final double GPS_NOISE_METERS = 30;
    private static final double METERS_PER_DEGREE = 111_320;
    /** Nobody crosses the festival for less of a set than this. */
    private static final Duration MIN_STAY = Duration.ofMinutes(20);
    /** How strongly loyal fans prefer their stage. */
    private static final double LOYALTY = 8;
    /** Tries to find a moment when a zone photo is not also a concert photo. */
    private static final int ZONE_ATTEMPTS = 50;

    private final FestivalProperties festival;
    private final PhotoMatcher matcher;
    private final List<Stage> zones;
    private final Map<Integer, List<Slot>> setsByNight;
    private final Map<Stage, Double> stagePopularity = new LinkedHashMap<>();

    SimulatedFans(List<Slot> program, List<Stage> sponsorZones, FestivalProperties festival) {
        this.festival = festival;
        this.matcher = new PhotoMatcher(program, festival.zone());
        this.zones = sponsorZones.stream().sorted(Comparator.comparing(Stage::getName)).toList();
        // Sorted, so that the order rows come back from the database changes nothing
        this.setsByNight = program.stream()
                .filter(s -> s.getStage().getType() == StageType.STAGE)
                .sorted(Comparator.comparing(Slot::getStartsAt).thenComparing(s -> s.getStage().getName())
                        .thenComparing(Slot::getArtist).thenComparing(Slot::getEndsAt))
                .collect(Collectors.groupingBy(s -> festival.nightOf(s.getStartsAt()), TreeMap::new,
                        Collectors.toList()));
        Map<String, Stage> stageByName = new HashMap<>();
        setsByNight.values().stream().flatMap(List::stream).forEach(slot -> stagePopularity.merge(
                stageByName.computeIfAbsent(slot.getStage().getName(), name -> slot.getStage()),
                popularity(slot), Double::sum));
    }

    boolean hasSets() {
        return !setsByNight.isEmpty();
    }

    /** Same shape as real ids. attempt: for the rare case when the id is already taken. */
    static String id(long seed, int index, int attempt) {
        String alphabet = RecapIds.ALPHABET;
        Random random = random(seed, index, 1 + attempt);
        return random.ints(RecapIds.LENGTH, 0, alphabet.length())
                .mapToObj(i -> String.valueOf(alphabet.charAt(i)))
                .collect(Collectors.joining());
    }

    Fan fan(long seed, int index) {
        Random random = random(seed, index, 0);
        int profileRoll = random.nextInt(100);
        Profile profile = profileRoll < LOYAL_PERCENT ? Profile.LOYAL
                : profileRoll < LOYAL_PERCENT + HOPPER_PERCENT ? Profile.HOPPER : Profile.TILL_MORNING;
        Stage favorite = pick(new ArrayList<>(stagePopularity.keySet()), stagePopularity::get, random);

        List<Integer> nights = new ArrayList<>(setsByNight.keySet());
        Collections.shuffle(nights, random);
        nights = nights.stream().limit(1 + weighted(NIGHTS_WEIGHTS, random)).sorted().toList();

        List<PhotoPoint> photos = new ArrayList<>();
        Map<String, Long> choices = new HashMap<>();
        Map<Integer, List<Stay>> staysByNight = new TreeMap<>();
        for (int night : nights) {
            List<Stay> stays = stays(pickSets(setsByNight.get(night), 2 + weighted(SETS_WEIGHTS, random),
                    profile, favorite, random));
            staysByNight.put(night, stays);
            for (Stay stay : stays) {
                int count = 1 + random.nextInt(MAX_PHOTOS_PER_SET);
                for (int i = 0; i < count; i++) {
                    String id = String.valueOf(photos.size());
                    LocalDateTime at = between(stay.from(), stay.to(), random);
                    if (percent(GPS_PERCENT, random)) {
                        photos.add(photoAt(stay.slot().getStage(), id, at, random));
                    } else {
                        photos.add(new PhotoPoint(id, at, null, null, null));
                        // What the fan answers if the app asks "who were you watching?"
                        choices.put(id, stay.slot().getId());
                    }
                }
            }
        }

        int zoneVisits = 0;
        if (percent(ZONE_PERCENT, random)) {
            for (Stage zone : zones) {
                int night = nights.get(random.nextInt(nights.size()));
                zoneVisits += visit(zone, night, staysByNight.get(night), photos, random) ? 1 : 0;
            }
        }

        // Fans make their recap in the two days after the festival
        LocalDateTime createdAt = festival.firstDay().plusDays(festival.nights()).atTime(12, 0)
                .plusSeconds(random.nextInt((int) Duration.ofDays(2).toSeconds()));
        return new Fan(new CreateRecapRequest(photos, choices, true, null, null), createdAt,
                events(createdAt, random), zoneVisits);
    }

    private static List<Slot> pickSets(List<Slot> tonight, int wanted, Profile profile, Stage favorite,
            Random random) {
        List<Slot> left = new ArrayList<>(tonight);
        List<Slot> picked = new ArrayList<>();
        if (profile == Profile.TILL_MORNING) {
            Slot last = Collections.max(left, Comparator.comparing(Slot::getEndsAt));
            left.remove(last);
            picked.add(last);
        }
        while (picked.size() < wanted && !left.isEmpty()) {
            Slot next = pick(left, slot -> popularity(slot) * switch (profile) {
                case LOYAL -> isAt(slot, favorite) ? LOYALTY : 1;
                case HOPPER -> 1 / Math.pow(1 + picked.stream().filter(p -> isAt(p, slot.getStage())).count(), 3);
                case TILL_MORNING -> 1;
            }, random);
            left.remove(next);
            picked.add(next);
            // A fan is in one place at a time
            if (stays(picked).stream().anyMatch(s -> isTooShort(s))) {
                picked.remove(next);
            }
        }
        return picked;
    }

    private static List<Stay> stays(List<Slot> sets) {
        List<Slot> sorted = sets.stream().sorted(Comparator.comparing(Slot::getStartsAt)).toList();
        List<Stay> stays = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            Slot slot = sorted.get(i);
            LocalDateTime leaves = slot.getEndsAt();
            if (i + 1 < sorted.size() && sorted.get(i + 1).getStartsAt().isBefore(leaves)) {
                leaves = sorted.get(i + 1).getStartsAt();
            }
            stays.add(new Stay(slot, slot.getStartsAt(), leaves));
        }
        return stays;
    }

    private static boolean isTooShort(Stay stay) {
        boolean leftEarly = stay.to().isBefore(stay.slot().getEndsAt());
        return leftEarly && Duration.between(stay.from(), stay.to()).compareTo(MIN_STAY) < 0;
    }

    /** Headliners play longer, and the crowd peaks between 21:00 and 01:00. */
    private static double popularity(Slot slot) {
        Duration length = Duration.between(slot.getStartsAt(), slot.getEndsAt());
        int hour = slot.getStartsAt().plus(length.dividedBy(2)).getHour();
        double atThisHour = hour >= 21 || hour < 1 ? 1 : hour >= 19 || hour < 3 ? .6 : .3;
        return Math.pow(length.toMinutes() / 60.0, 1.5) * atThisHour;
    }

    /**
     * A few photos at the zone, before the fan's first set or after the last one, at a moment when they
     * cannot be taken for a concert at a stage nearby.
     */
    private boolean visit(Stage zone, int night, List<Stay> stays, List<PhotoPoint> photos, Random random) {
        LocalDateTime nightStart = festival.firstDay().plusDays(night - 1).atTime(12, 0);
        LocalDateTime firstSet = stays.getFirst().from();
        LocalDateTime lastSetEnd = stays.stream().map(Stay::to).max(Comparator.naturalOrder()).orElseThrow();
        boolean visited = false;
        int wanted = 1 + random.nextInt(MAX_ZONE_PHOTOS);
        LocalDateTime arrival = null;
        for (int attempt = 0; attempt < ZONE_ATTEMPTS && wanted > 0; attempt++) {
            LocalDateTime at = arrival != null ? between(arrival, arrival.plusMinutes(20), random)
                    // Look further back with every try: a stage next to the zone may be busy all evening
                    : percent(75, random)
                    ? between(firstSet.minusMinutes(180 + 6 * attempt), firstSet.minusMinutes(5), random)
                    : between(lastSetEnd.plusMinutes(5), lastSetEnd.plusMinutes(90), random);
            PhotoPoint photo = photoAt(zone, String.valueOf(photos.size()), at, random);
            boolean sameNight = !at.isBefore(nightStart) && at.isBefore(nightStart.plusDays(1));
            boolean atConcert = matcher.match(List.of(photo)).photos().getFirst().status() == MatchStatus.MATCHED_GPS;
            if (sameNight && !atConcert && photos.size() < PhotoPoint.MAX_PER_REQUEST) {
                arrival = arrival == null ? at : arrival;
                photos.add(photo);
                visited = true;
                wanted--;
            }
        }
        return visited;
    }

    private static List<Event> events(LocalDateTime createdAt, Random random) {
        List<Event> events = new ArrayList<>();
        if (percent(SHARE_PERCENT, random)) {
            LocalDateTime sharedAt = createdAt.plusSeconds(60 + random.nextInt(600));
            events.add(new Event(RecapEventType.SHARE, sharedAt));
            if (percent(SHARE_VISITED_PERCENT, random)) {
                int visits = 1 + random.nextInt(MAX_LINK_VISITS);
                for (int i = 0; i < visits; i++) {
                    LocalDateTime visitedAt = sharedAt.plusSeconds(60 + random.nextInt(24 * 3600));
                    events.add(new Event(RecapEventType.LINK_VISIT, visitedAt));
                    if (percent(TICKETS_PERCENT, random)) {
                        events.add(new Event(RecapEventType.TICKETS_CLICK,
                                visitedAt.plusSeconds(5 + random.nextInt(120))));
                    }
                }
            }
        }
        return events;
    }

    /** A photo with GPS somewhere around the center, always inside the radius. */
    private static PhotoPoint photoAt(Stage place, String id, LocalDateTime at, Random random) {
        double distance = random.nextDouble() * Math.min(GPS_NOISE_METERS, place.getRadiusMeters() * .9);
        double direction = random.nextDouble() * 2 * Math.PI;
        double lat = place.getLat() + distance * Math.cos(direction) / METERS_PER_DEGREE;
        double lng = place.getLng() + distance * Math.sin(direction)
                / (METERS_PER_DEGREE * Math.cos(Math.toRadians(place.getLat())));
        return new PhotoPoint(id, at, null, lat, lng);
    }

    private static boolean isAt(Slot slot, Stage stage) {
        return slot.getStage().getName().equals(stage.getName());
    }

    private static LocalDateTime between(LocalDateTime from, LocalDateTime to, Random random) {
        return from.plusSeconds(random.nextInt((int) Duration.between(from, to).toSeconds() + 1));
    }

    private static boolean percent(int percent, Random random) {
        return random.nextInt(100) < percent;
    }

    private static int weighted(int[] weights, Random random) {
        List<Integer> indexes = new ArrayList<>();
        for (int i = 0; i < weights.length; i++) {
            indexes.add(i);
        }
        return pick(indexes, i -> weights[i], random);
    }

    private static <T> T pick(List<T> items, ToDoubleFunction<T> weight, Random random) {
        double roll = random.nextDouble() * items.stream().mapToDouble(weight).sum();
        for (T item : items) {
            roll -= weight.applyAsDouble(item);
            if (roll < 0) {
                return item;
            }
        }
        return items.getLast();
    }

    /** An own generator per fan and purpose (SplitMix64 over the inputs): no shared or global randomness. */
    private static Random random(long seed, int index, int purpose) {
        return new Random(mix(mix(mix(seed) + index) + purpose));
    }

    private static long mix(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
