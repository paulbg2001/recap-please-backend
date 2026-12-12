package com.recapplease.checkin;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** Sliding window per key, in memory: one server is enough for the festival demo. */
final class RateLimiter {

    private final int limit;
    private final Duration window;
    private final Map<String, Deque<Instant>> hits = new HashMap<>();
    private Instant nextCleanup = Instant.MIN;

    RateLimiter(int limit, Duration window) {
        this.limit = limit;
        this.window = window;
    }

    synchronized boolean allow(String key, Instant now) {
        Instant cutoff = now.minus(window);
        if (now.isAfter(nextCleanup)) {
            // Keys that went quiet must not stay forever
            hits.values().removeIf(times -> !times.peekLast().isAfter(cutoff));
            nextCleanup = now.plus(window);
        }
        Deque<Instant> times = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!times.isEmpty() && !times.peekFirst().isAfter(cutoff)) {
            times.pollFirst();
        }
        if (times.size() >= limit) {
            return false;
        }
        times.addLast(now);
        return true;
    }
}
