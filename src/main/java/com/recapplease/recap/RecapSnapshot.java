package com.recapplease.recap;

import java.time.LocalDateTime;
import java.util.List;

/**
 * {@code RecapSnapshot} from the data contract: what My Profile shows of a recap. Nothing read from a photo, not even its time.
 *
 * @param card null until a phone that showed the recap has sent it
 */
record RecapSnapshot(String recapId, LocalDateTime earnedAt, int year, String festival, Recap.Persona persona,
        List<ConcertSnapshot> concerts, FestivalCard card) {

    /** startsAt: when the set started, from the festival program. */
    record ConcertSnapshot(String artist, String stage, LocalDateTime startsAt, int minutes) {
    }

    static RecapSnapshot of(Recap recap, FestivalCard card) {
        return new RecapSnapshot(recap.id(), recap.createdAt(), recap.festival().year(), recap.festival().name(),
                recap.persona(), recap.concerts().stream()
                        .map(c -> new ConcertSnapshot(c.slot().artist(), c.slot().stage(), c.slot().startsAt(), c.minutes()))
                        .toList(), card);
    }
}
