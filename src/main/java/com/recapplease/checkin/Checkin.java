package com.recapplease.checkin;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Tokens earned at a place (M4). Where the fan stood is never stored: it only decides the check-in. */
@Entity
@Table(name = "checkin", uniqueConstraints =
        @UniqueConstraint(columnNames = {"wallet_id", "place_id", "festival_day"}))
class Checkin {

    @Id
    @GeneratedValue
    private Long id;

    @Column(name = "wallet_id", nullable = false, length = 12)
    private String walletId;

    @Column(name = "place_id", nullable = false)
    private long placeId;

    private int tokens;

    @Column(nullable = false)
    private LocalDateTime at;

    /** Noon to noon, like a festival night. */
    @Column(name = "festival_day", nullable = false)
    private LocalDate festivalDay;

    /** Made by the demo simulator, so that "Clear simulated" can remove it. */
    private boolean simulated;

    protected Checkin() {
    }

    Checkin(String walletId, long placeId, int tokens, LocalDateTime at, boolean simulated) {
        this.walletId = walletId;
        this.placeId = placeId;
        this.tokens = tokens;
        this.at = at;
        this.festivalDay = CheckinRules.festivalDay(at);
        this.simulated = simulated;
    }

    long getPlaceId() { return placeId; }
    int getTokens() { return tokens; }
    LocalDateTime getAt() { return at; }
}
