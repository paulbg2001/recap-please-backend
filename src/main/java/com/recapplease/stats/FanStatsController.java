package com.recapplease.stats;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The only statistics fans and guests can read: totals about everyone, never about one recap. */
@RestController
@RequestMapping("/api/stats")
class FanStatsController {

    private final StatsService stats;

    FanStatsController(StatsService stats) {
        this.stats = stats;
    }

    @GetMapping("/personas")
    PersonaStats personas() {
        return stats.personas();
    }
}
