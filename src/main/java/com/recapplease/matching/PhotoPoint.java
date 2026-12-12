package com.recapplease.matching;

import com.recapplease.lineup.Stage;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

/**
 * What the browser read from one photo's EXIF. Any field except id may be missing.
 * takenAt is the phone's own clock; offset ("+03:00") says which time zone that clock was on.
 */
public record PhotoPoint(@NotNull String id, LocalDateTime takenAt, String offset, Double lat, Double lng) {

    /** Fans pick about 20 photos; this only stops oversized requests. */
    public static final int MAX_PER_REQUEST = 200;

    /** Impossible coordinates count as no GPS. */
    public boolean hasGps() {
        return lat != null && lng != null && Math.abs(lat) <= 90 && Math.abs(lng) <= 180;
    }

    /** True when the photo has GPS and was taken inside the stage's or zone's radius. */
    public boolean isWithin(Stage stage) {
        return hasGps() && Math.round(PhotoMatcher.haversineMeters(stage.getLat(), stage.getLng(), lat, lng))
                <= stage.getRadiusMeters();
    }
}
