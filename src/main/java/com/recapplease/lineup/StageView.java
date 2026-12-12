package com.recapplease.lineup;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** A place as the web app sees it (types.ts Stage). Hours as "HH:mm". front: [lat, lng] corners, or null. */
public record StageView(Long id, String name, StageType type, double lat, double lng, int radiusMeters, String sponsor,
        String description, Integer tokens, String opensAt, String closesAt, boolean active,
        List<List<Double>> front) {

    static final DateTimeFormatter HOURS = DateTimeFormatter.ofPattern("HH:mm");

    public static StageView of(Stage stage) {
        return new StageView(stage.getId(), stage.getName(), stage.getType(), stage.getLat(), stage.getLng(),
                stage.getRadiusMeters(), stage.getSponsor(), stage.getDescription(), stage.getTokens(),
                hours(stage.getOpensAt()), hours(stage.getClosesAt()), stage.isActive(), stage.getFront());
    }

    static String hours(LocalTime time) {
        return time == null ? null : time.format(HOURS);
    }
}
