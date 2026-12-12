package com.recapplease.map;

/** A spot the organizer clicked on the map image (pixels of the original image) and its GPS position. */
public record CalibrationPoint(double x, double y, double lat, double lng) {

    String text() {
        return x + "," + y + "," + lat + "," + lng;
    }

    static CalibrationPoint parse(String text) {
        String[] v = text.split(",");
        return new CalibrationPoint(Double.parseDouble(v[0]), Double.parseDouble(v[1]),
                Double.parseDouble(v[2]), Double.parseDouble(v[3]));
    }
}
