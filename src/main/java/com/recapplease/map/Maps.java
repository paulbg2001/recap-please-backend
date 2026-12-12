package com.recapplease.map;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * The festival map (M1). The server only keeps the image and the calibration points: turning pixels into GPS and
 * back is done in the browser (M3), with the same points.
 */
@Service
class Maps implements SmartInitializingSingleton {

    /** Fewer can't tie the image to GPS; more than this is clicking for its own sake. */
    static final int MIN_POINTS = 3;
    static final int MAX_POINTS = 8;
    /** Three points this close to a line can't place anything: the triangle must cover a bit of the map. */
    static final double MIN_TRIANGLE_SHARE = 0.01;

    /**
     * Spots of the shipped map found on OpenStreetMap too (© OpenStreetMap contributors): the two entrances and the
     * corners of the paths. The map is illustrated: each is 4 to 21 m off the fitted position.
     */
    static final List<CalibrationPoint> SHIPPED_CALIBRATION = List.of(
            new CalibrationPoint(43, 90, 43.96684, 28.64106),
            new CalibrationPoint(225, 302, 43.96551, 28.64159),
            new CalibrationPoint(255, 487, 43.96456, 28.64137),
            new CalibrationPoint(515, 525, 43.96393, 28.64307),
            new CalibrationPoint(515, 170, 43.96559, 28.64387),
            new CalibrationPoint(870, 525, 43.96333, 28.64535),
            new CalibrationPoint(990, 790, 43.96181, 28.64573),
            new CalibrationPoint(450, 598, 43.96356, 28.64280));

    private final FestivalMapRepository maps;

    Maps(FestivalMapRepository maps) {
        this.maps = maps;
    }

    /** An empty database gets the map shipped in resources, calibrated. So does one that has it uncalibrated. */
    @Override
    public void afterSingletonsInstantiated() {
        FestivalMap map = maps.findById(FestivalMap.ID).orElse(null);
        if (map != null && !map.calibration().isEmpty()) {
            return;
        }
        try {
            byte[] shipped = new ClassPathResource("data/map.jpg").getContentAsByteArray();
            if (map == null) {
                map = new FestivalMap(MapImage.of(shipped));
            } else if (!Arrays.equals(map.getImage(), shipped)) {
                return;
            }
            map.setCalibration(SHIPPED_CALIBRATION);
            maps.save(map);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Transactional(readOnly = true)
    MapView view() {
        return MapView.of(map());
    }

    @Transactional(readOnly = true)
    FestivalMap map() {
        return maps.findById(FestivalMap.ID)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No festival map yet"));
    }

    /** A new image (optional) and its calibration: none, or 3–8 points. Nothing changes if anything is wrong. */
    @Transactional
    MapView replace(byte[] image, List<CalibrationPoint> calibration) {
        MapImage checked = image == null ? null : MapImage.of(image);
        FestivalMap map = maps.findById(FestivalMap.ID).orElse(null);
        if (map == null && checked == null) {
            throw bad("Upload the map image first");
        }
        int width = checked != null ? checked.width() : map.getWidth();
        int height = checked != null ? checked.height() : map.getHeight();
        check(calibration, width, height);

        if (map == null) {
            map = new FestivalMap(checked);
        } else if (checked != null) {
            map.setImage(checked);
        }
        map.setCalibration(calibration);
        return MapView.of(maps.save(map));
    }

    static void check(List<CalibrationPoint> points, int width, int height) {
        if (points.isEmpty()) {
            return;
        }
        if (points.size() < MIN_POINTS || points.size() > MAX_POINTS) {
            throw bad("Calibrate with " + MIN_POINTS + " to " + MAX_POINTS + " points, not " + points.size());
        }
        for (int i = 0; i < points.size(); i++) {
            CalibrationPoint p = points.get(i);
            String which = "Point " + (i + 1);
            if (!(p.x() >= 0 && p.x() <= width && p.y() >= 0 && p.y() <= height)) {
                throw bad(which + " is outside the map image");
            }
            if (!(Math.abs(p.lat()) <= 90 && Math.abs(p.lng()) <= 180)) {
                throw bad(which + " has impossible coordinates");
            }
        }
        if (largestTriangle(points, true) < MIN_TRIANGLE_SHARE * width * height) {
            throw bad("Pick points that form a triangle, spread across the map");
        }
        if (largestTriangle(points, false) == 0) {
            throw bad("The points have the same GPS position: copy each one from its own spot");
        }
    }

    /** Area of the largest triangle three of the points make, on the image or on the globe (degrees²). */
    private static double largestTriangle(List<CalibrationPoint> p, boolean pixels) {
        double best = 0;
        for (int a = 0; a < p.size(); a++) {
            for (int b = a + 1; b < p.size(); b++) {
                for (int c = b + 1; c < p.size(); c++) {
                    double area = pixels
                            ? area(p.get(a).x(), p.get(a).y(), p.get(b).x(), p.get(b).y(), p.get(c).x(), p.get(c).y())
                            : area(p.get(a).lng(), p.get(a).lat(), p.get(b).lng(), p.get(b).lat(), p.get(c).lng(), p.get(c).lat());
                    best = Math.max(best, area);
                }
            }
        }
        return best;
    }

    private static double area(double x1, double y1, double x2, double y2, double x3, double y3) {
        return Math.abs((x2 - x1) * (y3 - y1) - (x3 - x1) * (y2 - y1)) / 2;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
