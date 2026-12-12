package com.recapplease.checkin;

import java.time.LocalDateTime;
import java.util.List;

/** An anonymous token wallet: the id lives in the fan's browser. */
record WalletView(String id, int total, List<Item> items, Raffle raffle) {

    static final String ID_PATTERN = "[A-Za-z0-9]{12}";

    record Item(long placeId, String place, int tokens, LocalDateTime at, int night) {
    }

    /** entered: always false until the raffle (M6). */
    record Raffle(boolean entered) {
    }
}
