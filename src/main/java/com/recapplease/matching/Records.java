package com.recapplease.matching;

import com.recapplease.lineup.SlotView;
import java.util.List;

/** distanceMeters: distance to the nearest stage playing at that time, when the photo has GPS. */
record PhotoMatch(String photoId, MatchStatus status, SlotView slot, List<SlotView> candidates,
        Integer distanceMeters) {
}

record ConcertSeen(SlotView slot, int photos, int minutes) {
}

record MatchResult(List<PhotoMatch> photos, List<ConcertSeen> concerts) {
}
