package com.recapplease.matching;

import com.recapplease.lineup.Slot;
import com.recapplease.lineup.SlotView;
import com.recapplease.lineup.StageType;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Places photos on the festival program by capture time and, when available, GPS. */
public final class PhotoMatcher {

    /** Fans arrive early and stay for the last song: widen each set by this much. */
    static final Duration GRACE = Duration.ofMinutes(15);
    /** A concert with a single photo still counts as this long. */
    static final int MIN_CONCERT_MINUTES = 20;

    private final List<Slot> slots;
    private final ZoneId festivalZone;

    /** Sponsor zones are not concerts: their slots are left out. */
    public PhotoMatcher(List<Slot> slots, ZoneId festivalZone) {
        this.slots = slots.stream()
                .filter(s -> s.getStage().getType() == StageType.STAGE)
                .sorted(Comparator.comparing(Slot::getStartsAt).thenComparing(Slot::getId))
                .toList();
        this.festivalZone = festivalZone;
    }

    public MatchResult match(List<PhotoPoint> photos) {
        List<PhotoMatch> matches = photos.stream().map(this::matchOne).toList();
        return new MatchResult(matches, concertsFrom(photos, matches, Map.of()));
    }

    PhotoMatch matchOne(PhotoPoint photo) {
        LocalDateTime at = festivalTime(photo);
        if (at == null) {
            return new PhotoMatch(photo.id(), MatchStatus.NO_TIME, null, List.of(), null);
        }
        List<Slot> playing = slots.stream().filter(s -> isPlaying(s, at)).toList();
        List<SlotView> candidates = playing.stream().map(SlotView::of).toList();
        if (playing.isEmpty()) {
            return new PhotoMatch(photo.id(), MatchStatus.NO_SET_AT_THAT_TIME, null, candidates, null);
        }
        if (photo.hasGps()) {
            // Between two sets on the same stage both are "playing": take the one closer in time
            Slot nearest = playing.stream()
                    .min(Comparator.<Slot>comparingDouble(s -> distanceTo(s, photo))
                            .thenComparing(s -> timeOutside(s, at)))
                    .orElseThrow();
            int meters = (int) Math.round(distanceTo(nearest, photo));
            if (meters <= nearest.getStage().getRadiusMeters()) {
                return new PhotoMatch(photo.id(), MatchStatus.MATCHED_GPS, SlotView.of(nearest), candidates, meters);
            }
            return new PhotoMatch(photo.id(), MatchStatus.AWAY_FROM_STAGES, null, candidates, meters);
        }
        if (playing.size() == 1) {
            return new PhotoMatch(photo.id(), MatchStatus.MATCHED_TIME, candidates.getFirst(), candidates, null);
        }
        return new PhotoMatch(photo.id(), MatchStatus.AMBIGUOUS, null, candidates, null);
    }

    /**
     * Groups photos and videos per set; time at a set spans its first shot to the end of its last one
     * (a video lasts from its start for its duration).
     *
     * @param matches one per photo, in the same order, as returned by {@link #match}
     * @param choices photo id to slot id, for AMBIGUOUS photos; anything but a candidate is ignored
     */
    public List<Concert> concertsFrom(List<PhotoPoint> photos, List<PhotoMatch> matches, Map<String, Long> choices) {
        Map<Long, SlotView> slotsById = new LinkedHashMap<>();
        Map<Long, List<Shot>> shotsBySlot = new LinkedHashMap<>();
        for (int i = 0; i < matches.size(); i++) {
            SlotView slot = slotOf(matches.get(i), choices);
            if (slot == null) {
                continue;
            }
            slotsById.putIfAbsent(slot.id(), slot);
            LocalDateTime at = festivalTime(photos.get(i));
            shotsBySlot.computeIfAbsent(slot.id(), id -> new ArrayList<>())
                    .add(new Shot(at, at.plusSeconds(photos.get(i).seconds())));
        }
        return slotsById.values().stream()
                .map(slot -> concert(slot, shotsBySlot.get(slot.id())))
                .sorted(Comparator.comparing((Concert c) -> c.slot().startsAt()).thenComparing(c -> c.slot().id()))
                .toList();
    }

    /** The set a photo counts for: the matched one or, for AMBIGUOUS photos, the fan's choice. Null when none. */
    public static SlotView slotOf(PhotoMatch match, Map<String, Long> choices) {
        if (match.status() != MatchStatus.AMBIGUOUS) {
            return match.slot();
        }
        Long chosen = choices.get(match.photoId());
        return match.candidates().stream().filter(c -> c.id().equals(chosen)).findFirst().orElse(null);
    }

    /** One photo (start = end) or one video (start to start + duration), on the festival clock. */
    private record Shot(LocalDateTime start, LocalDateTime end) {
    }

    private static Concert concert(SlotView slot, List<Shot> shots) {
        LocalDateTime first = shots.stream().map(Shot::start).min(LocalDateTime::compareTo).orElseThrow();
        LocalDateTime last = shots.stream().map(Shot::end).max(LocalDateTime::compareTo).orElseThrow();
        int minutes = (int) Math.max(MIN_CONCERT_MINUTES, Duration.between(first, last).toMinutes());
        return new Concert(slot, shots.size(), minutes, first, last);
    }

    /** The photo's time on the festival clock: tourists' phones may still be on their home time zone. */
    public LocalDateTime festivalTime(PhotoPoint photo) {
        if (photo.takenAt() == null || photo.offset() == null) {
            return photo.takenAt();
        }
        try {
            return LocalDateTime.ofInstant(photo.takenAt().toInstant(ZoneOffset.of(photo.offset())), festivalZone);
        } catch (DateTimeException e) {
            // Some cameras write a blank or broken offset: same as none
            return photo.takenAt();
        }
    }

    private static boolean isPlaying(Slot slot, LocalDateTime at) {
        return !at.isBefore(slot.getStartsAt().minus(GRACE)) && !at.isAfter(slot.getEndsAt().plus(GRACE));
    }

    /** Zero during the set, otherwise how long before it or after it. */
    private static Duration timeOutside(Slot slot, LocalDateTime at) {
        if (at.isBefore(slot.getStartsAt())) {
            return Duration.between(at, slot.getStartsAt());
        }
        return at.isAfter(slot.getEndsAt()) ? Duration.between(slot.getEndsAt(), at) : Duration.ZERO;
    }

    private static double distanceTo(Slot slot, PhotoPoint photo) {
        return haversineMeters(slot.getStage().getLat(), slot.getStage().getLng(), photo.lat(), photo.lng());
    }

    public static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double earthRadius = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * earthRadius * Math.asin(Math.sqrt(a));
    }
}
