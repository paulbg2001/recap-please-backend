package com.recapplease.lineup;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** A place created or edited on the map in /admin (M1). Hours are "HH:mm" or both empty. */
public record PlaceRequest(
        @NotBlank @Size(max = 255) String name,
        @NotNull StageType type,
        @NotNull @Min(-90) @Max(90) Double lat,
        @NotNull @Min(-180) @Max(180) Double lng,
        @NotNull @Min(MIN_RADIUS) @Max(MAX_RADIUS) Integer radiusMeters,
        @Size(max = 255) String sponsor,
        @Size(max = 500) String description,
        @Min(0) @Max(MAX_TOKENS) Integer tokens,
        String opensAt,
        String closesAt,
        Boolean active) {

    /** Smaller than a booth is GPS noise; bigger than a field covers the whole festival. */
    static final int MIN_RADIUS = 10;
    static final int MAX_RADIUS = 500;
    /** More than this for one check-in would make every other activation pointless. */
    static final int MAX_TOKENS = 1000;

    LocalTime opensAtTime() {
        return time(opensAt, "opensAt");
    }

    LocalTime closesAtTime() {
        return time(closesAt, "closesAt");
    }

    /** Checks what the annotations can't: both hours or none, and no tokens on a concert stage. */
    void check() {
        boolean opens = opensAtTime() != null;
        boolean closes = closesAtTime() != null;
        if (opens != closes) {
            throw bad("Give both opening and closing hours, or neither");
        }
        if (opens && opensAtTime().equals(closesAtTime())) {
            throw bad("Opening and closing hours can't be the same");
        }
        if (type == StageType.STAGE && tokens != null && tokens > 0) {
            throw bad("Stages don't give tokens: make it an activation");
        }
    }

    private static LocalTime time(String text, String field) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(text.strip());
        } catch (DateTimeParseException e) {
            throw bad("Invalid " + field + " '" + text + "' (use 20:00)");
        }
    }

    static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
