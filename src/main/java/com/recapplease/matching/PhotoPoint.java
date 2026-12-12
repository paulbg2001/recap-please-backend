package com.recapplease.matching;

import java.time.LocalDateTime;

/** What the browser read from one photo's EXIF. Any field except id may be missing. */
public record PhotoPoint(String id, LocalDateTime takenAt, Double lat, Double lng) {

    boolean hasGps() {
        return lat != null && lng != null;
    }
}
