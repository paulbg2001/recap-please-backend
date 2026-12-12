package com.recapplease.raffle;

import java.time.LocalDateTime;
import java.util.List;

/** What every fan sees of the raffle: nothing about any other fan. */
record RaffleView(boolean open, LocalDateTime closesAt, List<PublicPrize> prizes, long totalTickets, int entrants) {

    record PublicPrize(long id, String name, String description, String sponsor, int quantity, String imageUrl) {

        static PublicPrize of(Prize p) {
            return new PublicPrize(p.getId(), p.getName(), p.getDescription(), p.getSponsor(), p.getQuantity(),
                    p.imageUrl());
        }
    }
}
