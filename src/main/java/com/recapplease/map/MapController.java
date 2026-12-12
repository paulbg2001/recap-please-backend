package com.recapplease.map;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** The festival map: read by everyone, replaced by the organizer (M1). */
@RestController
class MapController {

    /** The URL changes with every new image (?v=), so a day of cache never shows an old map. */
    private static final CacheControl IMAGE_CACHE = CacheControl.maxAge(Duration.ofDays(1)).cachePublic();

    private final Maps maps;

    MapController(Maps maps) {
        this.maps = maps;
    }

    @GetMapping("/api/map")
    MapView map() {
        return maps.view();
    }

    /** Open to anyone: an <img> can't send a token. It's the map the festival hands out anyway. */
    @GetMapping("/api/map/image")
    ResponseEntity<byte[]> image() {
        FestivalMap map = maps.map();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(map.getContentType()))
                .cacheControl(IMAGE_CACHE).body(map.getImage());
    }

    /** image: optional, a new map. calibration: JSON, [] or 3–8 points on the (new) image. */
    @PutMapping(value = "/api/admin/map", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    MapView replace(@RequestPart(value = "image", required = false) MultipartFile image,
            @RequestPart("calibration") List<CalibrationPoint> calibration) throws IOException {
        return maps.replace(image == null || image.isEmpty() ? null : image.getBytes(), calibration);
    }
}
