package com.recapplease.fan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * What a fan tells us about themselves: their favourite artist, for the recap, and where to find them, for a twin they
 * both said hi to. One row per fan, made at the first login (even when skipped, so it isn't asked again).
 */
@Entity
@Table(name = "fan_profile")
class FanProfile {

    /** The subject of the token: a demo account or a guest. */
    @Id
    private String fan;

    @Column(length = FanProfiles.MAX_ARTIST)
    private String favouriteArtist;

    /** Without the @. */
    @Column(length = FanProfiles.MAX_INSTAGRAM)
    private String instagram;

    @Column(length = FanProfiles.MAX_TIKTOK)
    private String tiktok;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    protected FanProfile() {
    }

    FanProfile(String fan) {
        this.fan = fan;
    }

    void update(String favouriteArtist, String instagram, String tiktok, LocalDateTime at) {
        this.favouriteArtist = favouriteArtist;
        this.instagram = instagram;
        this.tiktok = tiktok;
        this.updatedAt = at;
    }

    String getFavouriteArtist() { return favouriteArtist; }
    String getInstagram() { return instagram; }
    String getTiktok() { return tiktok; }
}
