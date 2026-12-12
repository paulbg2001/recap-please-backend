package com.recapplease.lineup;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** One song of a set, with the time it was most likely played. */
@Entity
@Table(name = "setlist_song")
class Song {

    @Id
    @GeneratedValue
    private Long id;

    private long slotId;
    @Column(nullable = false)
    private String title;
    @Column(nullable = false)
    private LocalDateTime startsAt;
    @Column(nullable = false)
    private LocalDateTime endsAt;

    protected Song() {
    }

    Song(long slotId, String title, LocalDateTime startsAt, LocalDateTime endsAt) {
        this.slotId = slotId;
        this.title = title;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    long getSlotId() { return slotId; }
    String getTitle() { return title; }
    LocalDateTime getStartsAt() { return startsAt; }
    LocalDateTime getEndsAt() { return endsAt; }
}
