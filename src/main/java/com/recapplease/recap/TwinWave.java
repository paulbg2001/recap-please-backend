package com.recapplease.recap;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/** A fan said hi to the fan closest to them. Neither is ever told who the other is. */
@Entity
@Table(name = "twin_wave", uniqueConstraints = @UniqueConstraint(columnNames = {"from_fan", "to_fan"}))
class TwinWave {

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

    protected TwinWave() {
    }

    TwinWave(String fromFan, String toFan, LocalDateTime at) {
        this.fromFan = fromFan;
        this.toFan = toFan;
        this.at = at;
    }
}
