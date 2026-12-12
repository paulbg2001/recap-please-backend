package com.recapplease.checkin;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class CheckinController {

    private static final int REQUESTS_PER_MINUTE = 20;

    private final CheckinService service;
    private final Clock clock;
    private final RateLimiter limiter = new RateLimiter(REQUESTS_PER_MINUTE, Duration.ofMinutes(1));

    CheckinController(CheckinService service, Clock clock) {
        this.service = service;
        this.clock = clock;
    }

    @PostMapping("/api/checkins")
    CheckinResult checkIn(@RequestBody @Valid CheckinRequest request, HttpServletRequest http) {
        if (!limiter.allow(http.getRemoteAddr(), clock.instant())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many requests, wait a minute");
        }
        return service.checkIn(request);
    }

    @GetMapping("/api/wallets/{id}")
    WalletView wallet(@PathVariable String id) {
        if (!id.matches(WalletView.ID_PATTERN)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid wallet id");
        }
        return service.wallet(id);
    }
}
