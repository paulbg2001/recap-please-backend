package com.recapplease.recap;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import org.hibernate.Length;

/** The poster a fan shared, shown in the preview of their link. */
@Entity
class RecapImage {

    @Id
    @Column(length = 8)
    private String recapId;

    @Column(nullable = false, length = Length.LONG32)
    private byte[] png;

    protected RecapImage() {
    }

    RecapImage(String recapId, byte[] png) {
        this.recapId = recapId;
        this.png = png;
    }

    byte[] getPng() { return png; }
}
