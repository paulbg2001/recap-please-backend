package com.recapplease.map;

import java.util.List;

/**
 * The map as the web app sees it (types.ts FestivalMap). imageUrl is relative to the backend and changes with
 * every new image, so browsers don't keep an old one.
 */
record MapView(String imageUrl, int width, int height, List<CalibrationPoint> calibration) {

    static MapView of(FestivalMap map) {
        return new MapView("/api/map/image?v=" + map.getUpdatedAt().toEpochMilli(), map.getWidth(), map.getHeight(),
                map.calibration());
    }
}
