package com.recapplease.lineup;

import java.time.LocalDateTime;

/** {@code Slot} from the data contract: the stage is referenced by name. */
public record SlotView(Long id, String artist, String stage, LocalDateTime startsAt, LocalDateTime endsAt,
        String spotifyArtistId) {

    public static SlotView of(Slot slot) {
        return new SlotView(slot.getId(), slot.getArtist(), slot.getStage().getName(),
                slot.getStartsAt(), slot.getEndsAt(), slot.getSpotifyArtistId());
    }
}
