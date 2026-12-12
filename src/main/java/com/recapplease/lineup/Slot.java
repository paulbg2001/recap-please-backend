package com.recapplease.lineup;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import java.time.LocalDateTime;

/**
 * One artist's set on one stage. Times are festival-local wall-clock time,
 * the same clock EXIF DateTimeOriginal uses on the fan's phone.
 */
@Entity
public class Slot {

    @Id
    @GeneratedValue
    private Long id;

    private String artist;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    private Stage stage;

    private LocalDateTime startsAt;
    private LocalDateTime endsAt;
    private String spotifyArtistId;

    protected Slot() {
    }

    public Slot(String artist, Stage stage, LocalDateTime startsAt, LocalDateTime endsAt) {
        this(artist, stage, startsAt, endsAt, null);
    }

    public Slot(String artist, Stage stage, LocalDateTime startsAt, LocalDateTime endsAt, String spotifyArtistId) {
        this.artist = artist;
        this.stage = stage;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.spotifyArtistId = spotifyArtistId;
    }

    public Long getId() { return id; }
    public String getArtist() { return artist; }
    public Stage getStage() { return stage; }
    public LocalDateTime getStartsAt() { return startsAt; }
    public LocalDateTime getEndsAt() { return endsAt; }
    public String getSpotifyArtistId() { return spotifyArtistId; }
}
