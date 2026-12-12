package com.recapplease.lineup;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import java.time.LocalTime;
import java.util.List;
import org.hibernate.annotations.ColumnDefault;

/** A place on the festival map: a stage, a sponsor zone or an activation (M1). */
@Entity
public class Stage {

    @Id
    @GeneratedValue
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    // Default lets ddl-auto=update add the column to a table that already has rows
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @ColumnDefault("'STAGE'")
    private StageType type;

    private double lat;
    private double lng;
    /** A photo within this many meters of the stage center counts as "at this stage". */
    private int radiusMeters;
    private String sponsor;

    @Column(length = 500)
    private String description;
    /** BP tokens a check-in here gives (M4); null or 0 gives none. */
    private Integer tokens;
    /** Daily opening hours on the festival clock; both null = always open. closesAt may be after midnight. */
    private LocalTime opensAt;
    private LocalTime closesAt;
    /** Inactive places stay in the admin, hidden from fans. */
    @Column(nullable = false)
    @ColumnDefault("true")
    private boolean active = true;
    /** See {@link FrontArea}; null until the organizer draws it. */
    @Column(length = 600)
    private String front;

    protected Stage() {
    }

    public Stage(String name, double lat, double lng, int radiusMeters) {
        this(name, StageType.STAGE, lat, lng, radiusMeters, null);
    }

    public Stage(String name, StageType type, double lat, double lng, int radiusMeters, String sponsor) {
        this.name = name;
        this.type = type;
        this.lat = lat;
        this.lng = lng;
        this.radiusMeters = radiusMeters;
        this.sponsor = sponsor;
    }

    /** Everything an organizer edits on the map. */
    public void update(PlaceRequest place) {
        if (place.type() != StageType.STAGE || place.front() != null && place.front().isEmpty()) {
            this.front = null;
        } else if (place.front() != null) {
            this.front = FrontArea.text(place.front());
        } else if (front != null) {
            // An editor that doesn't know about the area: it goes along with its stage
            this.front = FrontArea.text(FrontArea.moved(getFront(), place.lat() - lat, place.lng() - lng));
        }
        this.name = place.name().strip();
        this.type = place.type();
        this.lat = place.lat();
        this.lng = place.lng();
        this.radiusMeters = place.radiusMeters();
        this.sponsor = blankToNull(place.sponsor());
        this.description = blankToNull(place.description());
        this.tokens = place.tokens();
        this.opensAt = place.opensAtTime();
        this.closesAt = place.closesAtTime();
        this.active = place.active() == null || place.active();
    }

    /** The optional columns of stages.csv: description, tokens, hours, active. */
    void details(String description, Integer tokens, LocalTime opensAt, LocalTime closesAt, boolean active) {
        this.description = description;
        this.tokens = tokens;
        this.opensAt = opensAt;
        this.closesAt = closesAt;
        this.active = active;
    }

    void setFront(List<List<Double>> corners) {
        this.front = FrontArea.text(corners);
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public StageType getType() { return type; }
    public double getLat() { return lat; }
    public double getLng() { return lng; }
    public int getRadiusMeters() { return radiusMeters; }
    public String getSponsor() { return sponsor; }
    public String getDescription() { return description; }
    public Integer getTokens() { return tokens; }
    public LocalTime getOpensAt() { return opensAt; }
    public LocalTime getClosesAt() { return closesAt; }
    public boolean isActive() { return active; }
    public List<List<Double>> getFront() { return front == null ? null : FrontArea.parse(front); }
}
