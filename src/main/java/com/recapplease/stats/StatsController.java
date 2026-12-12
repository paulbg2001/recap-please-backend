package com.recapplease.stats;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** For the organizer's dashboard. Only organizers get here: see SecurityConfig. */
@RestController
@RequestMapping("/api/admin/stats")
class StatsController {

    private final StatsService stats;

    StatsController(StatsService stats) {
        this.stats = stats;
    }

    @GetMapping("/concerts")
    List<ConcertStat> concerts() {
        return stats.concerts();
    }

    @GetMapping("/heatmap")
    Heatmap heatmap() {
        return stats.heatmap();
    }

    @GetMapping("/activations")
    List<ActivationStat> activations() {
        return stats.activations();
    }

    @GetMapping("/activations/totals")
    ActivationTotals activationTotals() {
        return stats.activationTotals();
    }

    @GetMapping("/reach")
    Reach reach() {
        return stats.reach();
    }
}
