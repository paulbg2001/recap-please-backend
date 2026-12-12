package com.recapplease.checkin;

import java.time.LocalDateTime;
import java.util.List;

/** An anonymous token wallet: the id lives in the fan's browser. */
public record WalletView(String id, int total, List<Item> items, Raffle raffle) {

    public static final String ID_PATTERN = "[A-Za-z0-9]{12}";

    public record Item(long placeId, String place, int tokens, LocalDateTime at, int night) {
    }

    /** entered: the wallet is in the raffle (M6). */
    public record Raffle(boolean entered) {
    }
}
