package com.recapplease.matching;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

/**
 * What the browser read from one photo's EXIF. Any field except id may be missing.
 * takenAt is the phone's own clock; offset ("+03:00") says which time zone that clock was on.
 */
public record PhotoPoint(@NotNull String id, LocalDateTime takenAt, String offset, Double lat, Double lng) {

    /** Impossible coordinates count as no GPS. */
    boolean hasGps() {
        return lat != null && lng != null && Math.abs(lat) <= 90 && Math.abs(lng) <= 180;
    }
}
