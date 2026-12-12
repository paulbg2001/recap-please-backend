package com.recapplease.lineup;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The first stages.csv had made-up positions, 1.5 km from the festival grounds: no real photo would match a stage.
 * Moves the stages that are still exactly there. One the organizer has placed is never touched.
 */
@Component
class PlaceholderPositions implements SmartInitializingSingleton {

    private record Move(String name, double oldLat, double oldLng, int oldRadius, double lat, double lng, int radius) {
    }

    /** The new values are those of stages.csv. */
    private static final Move[] MOVES = {
        new Move("Main Stage", 43.9505, 28.6365, 120, 43.96402, 28.64134, 100),
        new Move("Beach Stage", 43.9483, 28.6385, 100, 43.96343, 28.64338, 60),
        new Move("Club Stage", 43.9520, 28.6340, 80, 43.96291, 28.64455, 50),
    };

    private final JdbcTemplate jdbc;

    PlaceholderPositions(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void afterSingletonsInstantiated() {
        for (Move m : MOVES) {
            jdbc.update("""
                    update stage set lat = ?, lng = ?, radius_meters = ?
                    where name = ? and lat = ? and lng = ? and radius_meters = ?""",
                    m.lat(), m.lng(), m.radius(), m.name(), m.oldLat(), m.oldLng(), m.oldRadius());
        }
    }
}
