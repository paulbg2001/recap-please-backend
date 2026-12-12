package com.recapplease.matching;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Prototype only: the test page reports what it read from each photo (file type, device,
 * raw EXIF time, GPS or not), so uploads from real phones can be inspected afterwards.
 */
@RestController
@RequestMapping("/api/diagnostics")
class DiagnosticsController {

    private static final Logger log = LoggerFactory.getLogger(DiagnosticsController.class);

    record Report(LocalDateTime receivedAt, String userAgent, List<Map<String, Object>> photos) {
    }

    private final List<Report> reports = new CopyOnWriteArrayList<>();

    @PostMapping
    void receive(@RequestBody Report report) {
        Report stamped = new Report(LocalDateTime.now(), report.userAgent(), report.photos());
        reports.add(stamped);
        log.info("Upload from {}: {} photos", stamped.userAgent(), stamped.photos().size());
        stamped.photos().forEach(photo -> log.info("  {}", photo));
    }

    @GetMapping
    List<Report> all() {
        return reports;
    }
}
