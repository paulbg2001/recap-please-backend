package com.recapplease.raffle;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** One row. Without it, the raffle is closed. */
@Entity
@Table(name = "raffle_settings")
class RaffleSettings {

    static final long ID = 1;

    @Id
    private Long id = ID;

    private boolean open;

    /** Festival local time; null = open until the organizer closes it. */
    private LocalDateTime closesAt;

    protected RaffleSettings() {
    }

    RaffleSettings(boolean open, LocalDateTime closesAt) {
        this.open = open;
        this.closesAt = closesAt;
    }

    boolean isOpenAt(LocalDateTime now) {
        return open && (closesAt == null || now.isBefore(closesAt));
    }

    boolean isOpen() { return open; }
    LocalDateTime getClosesAt() { return closesAt; }
}
