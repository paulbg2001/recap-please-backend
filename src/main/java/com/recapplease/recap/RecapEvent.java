package com.recapplease.recap;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import java.time.LocalDateTime;

@Entity
class RecapEvent {

    @Id
    @GeneratedValue
    private Long id;

    @Column(nullable = false, length = 8)
    private String recapId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RecapEventType type;

    @Column(nullable = false)
    private LocalDateTime at;

    protected RecapEvent() {
    }

    RecapEvent(String recapId, RecapEventType type, LocalDateTime at) {
        this.recapId = recapId;
        this.type = type;
        this.at = at;
    }
}
