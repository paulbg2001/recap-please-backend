package com.recapplease.settings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Next year, as the end of the recap tells it: the countdown, the tickets link, priority access. */
@RestController
class RecapSettingsController {

    private final RecapSettingsService settings;

    RecapSettingsController(RecapSettingsService settings) {
        this.settings = settings;
    }

    record SettingsRequest(LocalDateTime nextGatesOpenAt, @Size(max = 60) String nextDates, @Size(max = 60) String location,
            @Size(max = 500) String ticketsUrl, LocalDateTime ticketsOnSaleAt, boolean priorityAccess) {
    }

    @GetMapping("/api/recap/settings")
    RecapSettingsView current() {
        return settings.current();
    }

    @PutMapping("/api/admin/recap/settings")
    RecapSettingsView save(@RequestBody @Valid SettingsRequest request) {
        return settings.save(new RecapSettingsView(request.nextGatesOpenAt(), request.nextDates(), request.location(),
                request.ticketsUrl(), request.ticketsOnSaleAt(), request.priorityAccess()));
    }
}
