package com.recapplease.vote;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** Who a fan wants on next year's lineup. One per fan: the unique column is what stops a second one. */
@Entity
@Table(name = "next_year_vote")
class Vote {

    static final int MAX_NAME = 40;
    /** Some letters become several in a key ("ﬁ"). */
    static final int MAX_KEY = 120;

    @Id
    @GeneratedValue
    private Long id;

    /** The subject of the token: a demo account or a guest. */
    @Column(nullable = false, unique = true)
    private String fan;

    /** As the fan wrote it. */
    @Column(nullable = false, length = MAX_NAME)
    private String artist;

    /** The same for every spelling of a name: see {@link ArtistName}. */
    @Column(nullable = false, length = MAX_KEY)
    private String artistKey;

    @Column(nullable = false)
    private LocalDateTime at;

    protected Vote() {
    }

    Vote(String fan, ArtistName artist, LocalDateTime at) {
        this.fan = fan;
        this.artist = artist.text();
        this.artistKey = artist.key();
        this.at = at;
    }

    String getArtist() { return artist; }
    String getArtistKey() { return artistKey; }
}
