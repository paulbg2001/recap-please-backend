package com.recapplease.lineup;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** A place as the web app sees it (types.ts Stage). Hours as "HH:mm". */
public record StageView(Long id, String name, StageType type, double lat, double lng, int radiusMeters, String sponsor,
        String description, Integer tokens, String opensAt, String closesAt, boolean active) {

    static final DateTimeFormatter HOURS = DateTimeFormatter.ofPattern("HH:mm");

    public static StageView of(Stage stage) {
        return new StageView(stage.getId(), stage.getName(), stage.getType(), stage.getLat(), stage.getLng(),
                stage.getRadiusMeters(), stage.getSponsor(), stage.getDescription(), stage.getTokens(),
                hours(stage.getOpensAt()), hours(stage.getClosesAt()), stage.isActive());
    }

    static String hours(LocalTime time) {
        return time == null ? null : time.format(HOURS);
    }
}
