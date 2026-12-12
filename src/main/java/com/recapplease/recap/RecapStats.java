package com.recapplease.recap;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** The four festival ID stats of a recap, as the phone computed them. Null when one can't be measured. No times, no places. */
@Entity
@Table(name = "recap_stats")
class RecapStats {

    @Id
    private String recapId;
    /** Shares, 0 to 1. */
    private Double lateNight;
    private Double headliners;
    private Double frontRow;
    private Double distanceKm;

    protected RecapStats() {
    }

    RecapStats(String recapId, Values values) {
        this.recapId = recapId;
        this.lateNight = values.lateNight();
        this.headliners = values.headliners();
        this.frontRow = values.frontRow();
        this.distanceKm = values.distance();
    }

    Values values() {
        return new Values(lateNight, headliners, frontRow, distanceKm);
    }

    /** distance in km. Also the answer, where every number is a percentile. */
    record Values(Double lateNight, Double headliners, Double frontRow, Double distance) {

        static final Values NONE = new Values(null, null, null, null);
    }
}
