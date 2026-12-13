package com.recapplease.recap;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import org.hibernate.annotations.ColumnDefault;

/**
 * A fan said hi to the fan closest to them. The other one is asked whether to say hi back; neither learns who the other
 * is, unless both did: then each sees the Instagram or TikTok the other gave in their profile.
 */
@Entity
@Table(name = "twin_wave", uniqueConstraints = @UniqueConstraint(columnNames = {"from_fan", "to_fan"}))
class TwinWave {

    enum Status { PENDING, ACCEPTED, DECLINED }

    @Id
    @GeneratedValue
    private Long id;

    /** Subjects of tokens, like SavedRecap's accountId. */
    @Column(name = "from_fan", nullable = false)
    private String fromFan;
    @Column(name = "to_fan", nullable = false)
    private String toFan;
    @Column(nullable = false)
    private LocalDateTime at;

    // Default lets ddl-auto=update add the column to a table that already has rows
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @ColumnDefault("'PENDING'")
    private Status status = Status.PENDING;
    private LocalDateTime answeredAt;

    /** Overlap and sets in common when the wave was sent, for the one who receives it. */
    private Integer sharedSets;

    protected TwinWave() {
    }

    TwinWave(String fromFan, String toFan, LocalDateTime at, int sharedSets) {
        this.fromFan = fromFan;
        this.toFan = toFan;
        this.at = at;
        this.sharedSets = sharedSets;
    }

    void answer(boolean accept, LocalDateTime at) {
        this.status = accept ? Status.ACCEPTED : Status.DECLINED;
        this.answeredAt = at;
    }

    Long getId() { return id; }
    String getFromFan() { return fromFan; }
    String getToFan() { return toFan; }
    LocalDateTime getAt() { return at; }
    Status getStatus() { return status; }
    LocalDateTime getAnsweredAt() { return answeredAt; }
    Integer getSharedSets() { return sharedSets; }
}
