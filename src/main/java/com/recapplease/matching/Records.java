package com.recapplease.matching;

import com.recapplease.lineup.Slot;
import java.time.LocalDateTime;
import java.util.List;

record SlotView(Long id, String artist, String stage, LocalDateTime startsAt, LocalDateTime endsAt) {

    static SlotView of(Slot slot) {
        return new SlotView(slot.getId(), slot.getArtist(), slot.getStage().getName(),
                slot.getStartsAt(), slot.getEndsAt());
    }
}

/** distanceMeters: distance to the nearest stage playing at that time, when the photo has GPS. */
record PhotoMatch(String photoId, MatchStatus status, SlotView slot, List<SlotView> candidates,
        Integer distanceMeters) {
}

record ConcertSeen(SlotView slot, int photos, int minutes) {
}

record MatchResult(List<PhotoMatch> photos, List<ConcertSeen> concerts) {
}
