package com.recapplease.lineup;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import org.hibernate.annotations.ColumnDefault;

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

    public Long getId() { return id; }
    public String getName() { return name; }
    public StageType getType() { return type; }
    public double getLat() { return lat; }
    public double getLng() { return lng; }
    public int getRadiusMeters() { return radiusMeters; }
    public String getSponsor() { return sponsor; }
}
