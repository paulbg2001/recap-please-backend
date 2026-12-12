package com.recapplease.raffle;

import java.time.LocalDateTime;
import java.util.List;

/** A draw as the organizer sees it, with masked emails. */
record DrawView(long id, LocalDateTime at, long seed, long ticketsTotal, int entrants, List<Winner> winners) {

    record Winner(long prizeId, String prize, String walletId, int tickets, String emailMasked) {
    }
}
