package com.recapplease.raffle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/** The draw, without Spring: every token is a ticket, and the same seed on the same data gives the same winners. */
final class RaffleDrawer {

    record Entry(String walletId, int tickets) {
    }

    record PrizeUnits(long prizeId, int quantity) {
    }

    record Winner(long prizeId, String walletId, int tickets) {
    }

    private RaffleDrawer() {
    }

    /** Prizes in the given order, each unit to a different wallet: a winner leaves the urn. */
    static List<Winner> draw(List<Entry> entries, List<PrizeUnits> prizes, long seed) {
        // Sorted, so that the order the database returns them in changes nothing
        List<Entry> urn = new ArrayList<>(entries.stream().filter(e -> e.tickets() > 0)
                .sorted(Comparator.comparing(Entry::walletId)).toList());
        long total = urn.stream().mapToLong(Entry::tickets).sum();
        SplittableRandom random = new SplittableRandom(seed);
        List<Winner> winners = new ArrayList<>();
        for (PrizeUnits prize : prizes) {
            for (int unit = 0; unit < prize.quantity() && !urn.isEmpty(); unit++) {
                long ticket = random.nextLong(total);
                int index = 0;
                while (ticket >= urn.get(index).tickets()) {
                    ticket -= urn.get(index).tickets();
                    index++;
                }
                Entry winner = urn.remove(index);
                total -= winner.tickets();
                winners.add(new Winner(prize.prizeId(), winner.walletId(), winner.tickets()));
            }
        }
        return winners;
    }
}
