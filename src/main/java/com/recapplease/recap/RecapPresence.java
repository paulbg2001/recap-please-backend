package com.recapplease.recap;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import java.time.LocalDateTime;

/** A fan was at a stage or sponsor zone at this time. Never coordinates. Written only when the fan shares stats. */
@Entity
class RecapPresence {

    @Id
    @GeneratedValue
    private Long id;

    @Column(nullable = false, length = 8)
    private String recapId;
    /** Not a foreign key, like {@link RecapConcert}'s slotId. */
    private long stageId;
    @Column(nullable = false)
    private LocalDateTime at;

    protected RecapPresence() {
    }

    RecapPresence(String recapId, long stageId, LocalDateTime at) {
        this.recapId = recapId;
        this.stageId = stageId;
        this.at = at;
    }
}
