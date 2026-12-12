package com.recapplease.raffle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.Length;

@Entity
@Table(name = "prize")
class Prize {

    @Id
    @GeneratedValue
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(length = 500)
    private String description;

    private String sponsor;

    @Column(length = Length.LONG32)
    private byte[] image;

    private String imageType;

    private int quantity;

    private boolean active;

    /** The organizer's order: the first prize is drawn first and shown on top. */
    private int sort;

    protected Prize() {
    }

    Prize(int sort) {
        this.sort = sort;
    }

    void update(String name, String description, String sponsor, int quantity, boolean active) {
        this.name = name;
        this.description = description;
        this.sponsor = sponsor;
        this.quantity = quantity;
        this.active = active;
    }

    void setImage(byte[] image, String imageType) {
        this.image = image;
        this.imageType = imageType;
    }

    void setSort(int sort) {
        this.sort = sort;
    }

    Long getId() { return id; }
    String getName() { return name; }
    String getDescription() { return description; }
    String getSponsor() { return sponsor; }
    byte[] getImage() { return image; }
    String getImageType() { return imageType; }
    int getQuantity() { return quantity; }
    boolean isActive() { return active; }
    int getSort() { return sort; }

    String imageUrl() {
        return imageType == null ? null : "/api/prizes/" + id + "/image";
    }
}
