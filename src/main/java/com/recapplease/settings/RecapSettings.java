package com.recapplease.settings;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** One row: what the end of the recap says about next year, set by the organizer. Without it, the defaults. */
@Entity
@Table(name = "recap_settings")
class RecapSettings {

    static final long ID = 1;

    @Id
    private Long id = ID;

    /** When the gates open next year, festival time: the countdown. */
    private LocalDateTime nextGatesOpenAt;

    /** As fans read it: "7–11 July 2027". */
    @Column(length = 60)
    private String nextDates;

    @Column(length = 60)
    private String location;

    /** Where next year's tickets are sold; null hides the button. */
    @Column(length = 500)
    private String ticketsUrl;

    /** When everybody can buy, festival time; null until announced. */
    private LocalDateTime ticketsOnSaleAt;

    /** Fans with a recap get a code to buy 24 h before everyone else. Needs ticketsOnSaleAt. */
    private boolean priorityAccess;

    protected RecapSettings() {
    }

    RecapSettings(RecapSettingsView view) {
        this.nextGatesOpenAt = view.nextGatesOpenAt();
        this.nextDates = view.nextDates();
        this.location = view.location();
        this.ticketsUrl = view.ticketsUrl();
        this.ticketsOnSaleAt = view.ticketsOnSaleAt();
        this.priorityAccess = view.priorityAccess();
    }

    RecapSettingsView view() {
        return new RecapSettingsView(nextGatesOpenAt, nextDates, location, ticketsUrl, ticketsOnSaleAt, priorityAccess);
    }
}
