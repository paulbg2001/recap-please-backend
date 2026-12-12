package com.recapplease.recap;

import com.recapplease.matching.Concert;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import java.time.LocalDateTime;

/** One fan at one set, for statistics. Written only when the fan shares stats. */
@Entity
class RecapConcert {

    @Id
    @GeneratedValue
    private Long id;

    @Column(nullable = false, length = 8)
    private String recapId;
    /** Not a foreign key: importing a new program must not fail because of old recaps. */
    private long slotId;
    private int photos;
    private int minutes;
    private LocalDateTime firstAt;
    private LocalDateTime lastAt;

    protected RecapConcert() {
    }

    RecapConcert(String recapId, Concert concert) {
        this.recapId = recapId;
        this.slotId = concert.slot().id();
        this.photos = concert.photos();
        this.minutes = concert.minutes();
        this.firstAt = concert.firstPhotoAt();
        this.lastAt = concert.lastPhotoAt();
    }
}
