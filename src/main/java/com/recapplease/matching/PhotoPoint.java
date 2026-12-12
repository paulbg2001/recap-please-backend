package com.recapplease.matching;

import com.recapplease.lineup.Stage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDateTime;

/**
 * What the browser read from one photo's EXIF or one video's metadata. Any field except id may be missing.
 * takenAt is the phone's own clock; offset ("+03:00") says which time zone that clock was on.
 * durationSeconds is set for videos only: the fan was there from takenAt for that long.
 */
public record PhotoPoint(@NotNull String id, LocalDateTime takenAt, String offset, Double lat, Double lng,
        @PositiveOrZero @Max(PhotoPoint.MAX_VIDEO_SECONDS) Integer durationSeconds) {

    /** Fans pick about 20 photos and videos; this only stops oversized requests. */
    public static final int MAX_PER_REQUEST = 200;
    /** A whole set filmed is about 2 hours; longer is a broken file, not a fan. */
    public static final int MAX_VIDEO_SECONDS = 4 * 60 * 60;

    /** A photo: no duration. */
    public PhotoPoint(String id, LocalDateTime takenAt, String offset, Double lat, Double lng) {
        this(id, takenAt, offset, lat, lng, null);
    }

    /** Seconds the shot covers: 0 for a photo. */
    public int seconds() {
        return durationSeconds == null ? 0 : Math.max(0, Math.min(durationSeconds, MAX_VIDEO_SECONDS));
    }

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
