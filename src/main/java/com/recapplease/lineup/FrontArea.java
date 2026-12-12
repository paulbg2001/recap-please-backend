package com.recapplease.lineup;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** The area right in front of a stage, as [lat, lng] corners. Kept as "lat lng;lat lng;…", also in stages.csv. */
final class FrontArea {

    static final int MIN_CORNERS = 3;
    static final int MAX_CORNERS = 12;
    /** Degrees: about 500 m, the largest radius a stage can have. */
    private static final double MAX_OFFSET = 0.0065;

    private FrontArea() {
    }

    /** What is wrong with it, or null. Corners far from the stage are a mistake: swapped numbers, or another stage. */
    static String problem(List<List<Double>> corners, double lat, double lng) {
        if (corners.size() < MIN_CORNERS || corners.size() > MAX_CORNERS) {
            return "front needs " + MIN_CORNERS + " to " + MAX_CORNERS + " corners, not " + corners.size();
        }
        for (List<Double> corner : corners) {
            if (corner == null || corner.size() != 2 || corner.stream().anyMatch(Objects::isNull)) {
                return "each corner of front is [lat, lng]";
            }
            // Written this way so that NaN is rejected too
            if (!(Math.abs(corner.get(0) - lat) <= MAX_OFFSET && Math.abs(corner.get(1) - lng) <= MAX_OFFSET)) {
                return "front is too far from the stage";
            }
        }
        return null;
    }

    static String text(List<List<Double>> corners) {
        return String.join(";", corners.stream().map(c -> c.get(0) + " " + c.get(1)).toList());
    }

    /** @throws NumberFormatException when it isn't one */
    static List<List<Double>> parse(String text) {
        List<List<Double>> corners = new ArrayList<>();
        for (String corner : text.split(";")) {
            String[] v = corner.strip().split("\\s+");
            if (v.length != 2) {
                throw new NumberFormatException(corner);
            }
            corners.add(List.of(Double.parseDouble(v[0]), Double.parseDouble(v[1])));
        }
        return corners;
    }

    /** The same area after its stage moved. */
    static List<List<Double>> moved(List<List<Double>> corners, double byLat, double byLng) {
        return corners.stream().map(c -> List.of(c.get(0) + byLat, c.get(1) + byLng)).toList();
    }
}
