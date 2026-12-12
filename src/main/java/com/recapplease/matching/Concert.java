package com.recapplease.matching;

import com.recapplease.lineup.SlotView;
import java.time.LocalDateTime;

/** One set the fan was at. Photo times are festival-local, whatever clock the phone was on. */
public record Concert(SlotView slot, int photos, int minutes, LocalDateTime firstPhotoAt, LocalDateTime lastPhotoAt) {
}
