package com.recapplease.matching;

import com.recapplease.lineup.Slot;
import com.recapplease.lineup.SlotView;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Places photos on the festival program by capture time and, when available, GPS. */
final class PhotoMatcher {

    /** Fans arrive early and stay for the last song: widen each set by this much. */
    static final Duration GRACE = Duration.ofMinutes(15);
    /** A concert with a single photo still counts as this long. */
    static final int MIN_CONCERT_MINUTES = 20;

    private final List<Slot> slots;

    PhotoMatcher(List<Slot> slots) {
        this.slots = slots;
    }

    MatchResult match(List<PhotoPoint> photos) {
        List<PhotoMatch> matches = photos.stream().map(this::matchOne).toList();
        return new MatchResult(matches, concertsSeen(photos, matches));
    }

    PhotoMatch matchOne(PhotoPoint photo) {
        if (photo.takenAt() == null) {
            return new PhotoMatch(photo.id(), MatchStatus.NO_TIME, null, List.of(), null);
        }
        List<Slot> playing = slots.stream().filter(s -> isPlaying(s, photo.takenAt())).toList();
        List<SlotView> candidates = playing.stream().map(SlotView::of).toList();
        if (playing.isEmpty()) {
            return new PhotoMatch(photo.id(), MatchStatus.NO_SET_AT_THAT_TIME, null, candidates, null);
        }
        if (photo.hasGps()) {
            Slot nearest = playing.stream()
                    .min(Comparator.comparingDouble(s -> distanceTo(s, photo)))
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

    private static boolean isPlaying(Slot slot, LocalDateTime at) {
        return !at.isBefore(slot.getStartsAt().minus(GRACE)) && !at.isAfter(slot.getEndsAt().plus(GRACE));
    }

    private static double distanceTo(Slot slot, PhotoPoint photo) {
        return haversineMeters(slot.getStage().getLat(), slot.getStage().getLng(), photo.lat(), photo.lng());
    }

    static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double earthRadius = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * earthRadius * Math.asin(Math.sqrt(a));
    }

    /** Groups matched photos per set; time at a set spans its first to last photo. */
    private static List<ConcertSeen> concertsSeen(List<PhotoPoint> photos, List<PhotoMatch> matches) {
        Map<Long, SlotView> slotsById = new LinkedHashMap<>();
        Map<Long, List<LocalDateTime>> timesBySlot = new LinkedHashMap<>();
        for (int i = 0; i < matches.size(); i++) {
            SlotView slot = matches.get(i).slot();
            if (slot == null) {
                continue;
            }
            slotsById.putIfAbsent(slot.id(), slot);
            timesBySlot.computeIfAbsent(slot.id(), id -> new ArrayList<>()).add(photos.get(i).takenAt());
        }
        return slotsById.values().stream()
                .map(slot -> {
                    List<LocalDateTime> times = timesBySlot.get(slot.id());
                    LocalDateTime first = times.stream().min(LocalDateTime::compareTo).orElseThrow();
                    LocalDateTime last = times.stream().max(LocalDateTime::compareTo).orElseThrow();
                    int minutes = (int) Math.max(MIN_CONCERT_MINUTES, Duration.between(first, last).toMinutes());
                    return new ConcertSeen(slot, times.size(), minutes);
                })
                .sorted(Comparator.comparing(c -> c.slot().startsAt()))
                .toList();
    }
}
