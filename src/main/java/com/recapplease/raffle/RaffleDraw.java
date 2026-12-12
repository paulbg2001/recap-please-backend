package com.recapplease.raffle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.Length;

/** A finished draw, kept as it was: later changes to prizes or wallets don't rewrite it. */
@Entity
@Table(name = "raffle_draw")
class RaffleDraw {

    @Id
    @GeneratedValue
    private Long id;

    private LocalDateTime at;

    private long seed;

    private long ticketsTotal;

    private int entrants;

    /** JSON: a list of {prizeId, prize, walletId, tickets}. */
    @Column(nullable = false, length = Length.LONG32)
    private String winners;

    protected RaffleDraw() {
    }

    RaffleDraw(LocalDateTime at, long seed, long ticketsTotal, int entrants, String winners) {
        this.at = at;
        this.seed = seed;
        this.ticketsTotal = ticketsTotal;
        this.entrants = entrants;
        this.winners = winners;
    }

    Long getId() { return id; }
    LocalDateTime getAt() { return at; }
    long getSeed() { return seed; }
    long getTicketsTotal() { return ticketsTotal; }
    int getEntrants() { return entrants; }
    String getWinners() { return winners; }
}
