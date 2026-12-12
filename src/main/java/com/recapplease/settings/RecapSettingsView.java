package com.recapplease.settings;

import java.time.LocalDateTime;

/**
 * The organizer's settings for the end of the recap (types.ts RecapSettings). Festival local times.
 * Fans read them too: nothing here is secret.
 */
public record RecapSettingsView(LocalDateTime nextGatesOpenAt, String nextDates, String location, String ticketsUrl,
        LocalDateTime ticketsOnSaleAt, boolean priorityAccess) {
}
