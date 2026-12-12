package com.recapplease.lineup;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;

@Entity
public class Stage {

    @Id
    @GeneratedValue
    private Long id;

    private String name;
    private double lat;
    private double lng;
    /** A photo within this many meters of the stage center counts as "at this stage". */
    private int radiusMeters;

    protected Stage() {
    }

    public Stage(String name, double lat, double lng, int radiusMeters) {
        this.name = name;
        this.lat = lat;
        this.lng = lng;
        this.radiusMeters = radiusMeters;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public double getLat() { return lat; }
    public double getLng() { return lng; }
    public int getRadiusMeters() { return radiusMeters; }
}
