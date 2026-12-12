package com.recapplease.map;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.hibernate.Length;

/** The festival map: one row, the organizer's image and the points that tie its pixels to GPS (M1). */
@Entity
class FestivalMap {

    /** There is only one map. */
    static final long ID = 1;

    @Id
    private Long id = ID;

    @Column(nullable = false, length = Length.LONG32)
    private byte[] image;

    @Column(nullable = false)
    private String contentType;

    private int width;
    private int height;

    /** "x,y,lat,lng;x,y,lat,lng;…", empty until calibrated. */
    @Column(nullable = false, length = 2000)
    private String calibration = "";

    @Column(nullable = false)
    private Instant updatedAt;

    protected FestivalMap() {
    }

    FestivalMap(MapImage image) {
        setImage(image);
    }

    void setImage(MapImage image) {
        this.image = image.bytes();
        this.contentType = image.contentType();
        this.width = image.width();
        this.height = image.height();
        this.updatedAt = Instant.now();
    }

    void setCalibration(List<CalibrationPoint> points) {
        this.calibration = String.join(";", points.stream().map(CalibrationPoint::text).toList());
        this.updatedAt = Instant.now();
    }

    List<CalibrationPoint> calibration() {
        return calibration.isEmpty() ? List.of()
                : Arrays.stream(calibration.split(";")).map(CalibrationPoint::parse).toList();
    }

    byte[] getImage() { return image; }
    String getContentType() { return contentType; }
    int getWidth() { return width; }
    int getHeight() { return height; }
    Instant getUpdatedAt() { return updatedAt; }
}
