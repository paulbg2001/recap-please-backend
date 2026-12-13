package com.recapplease.recap;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.LocalDateTime;
import org.hibernate.Length;
import org.springframework.data.domain.Persistable;

/** One saved recap: the JSON the fan sees plus the columns statistics need. */
@Entity
@Table(name = "recap")
class SavedRecap implements Persistable<String> {

    @Id
    @Column(length = 8)
    private String id;

    @Column(nullable = false)
    private LocalDateTime createdAt;
    private boolean shareStats;
    /** True only for recaps made by {@link RecapSimulator}. */
    private boolean simulated;
    private Integer night;
    private int photoCount;
    private int sets;
    private int totalMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PersonaKey persona;

    @Column(nullable = false, length = Length.LONG32)
    private String payload;

    /** The festival ID its owner last saw, as JSON; null until their phone sends it. Survives a new answer: the phone sends the next one. */
    @Column(length = Length.LONG32)
    private String card;

    /** The subject of the token it was made with: a demo account or a guest. Null when simulated. */
    private String accountId;

    /** Makes save() insert, so that an id already in use fails instead of overwriting that recap. */
    @Transient
    private boolean unsaved = true;

    protected SavedRecap() {
    }

    SavedRecap(Recap recap, boolean shareStats, String accountId, String payload, boolean simulated) {
        this.id = recap.id();
        this.createdAt = recap.createdAt();
        this.accountId = accountId;
        this.simulated = simulated;
        this.update(recap, shareStats, payload);
    }

    /** The same recap, computed again: its id, owner and creation time stay. */
    final void update(Recap recap, boolean shareStats, String payload) {
        this.shareStats = shareStats;
        this.night = recap.night();
        this.photoCount = recap.photoCount();
        this.sets = recap.concerts().size();
        this.totalMinutes = recap.totalMinutes();
        this.persona = recap.persona().key();
        this.payload = payload;
    }

    @Override
    public String getId() { return id; }

    @Override
    public boolean isNew() { return unsaved; }

    @PostLoad
    @PostPersist
    void markSaved() { unsaved = false; }

    boolean isOwnedBy(String user) { return accountId != null && accountId.equals(user); }

    String getPayload() { return payload; }
    String getCard() { return card; }
    void setCard(String card) { this.card = card; }
    LocalDateTime getCreatedAt() { return createdAt; }
    boolean isShareStats() { return shareStats; }
    int getSets() { return sets; }
}
