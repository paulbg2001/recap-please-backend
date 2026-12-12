package com.recapplease.checkin;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** Pure rules of a check-in, without Spring. */
final class CheckinRules {

    /** A worse GPS fix can't tell one stand from the next. */
    static final double MAX_ACCURACY_METERS = 75;
    /** How much of the phone's own error we give the fan: more would let them claim from far away. */
    static final double MAX_ALLOWED_ERROR_METERS = 30;
    /** A festival day runs from noon to noon, like a festival night. */
    private static final int DAY_STARTS_AT_HOUR = 12;

    private CheckinRules() {
    }

    static LocalDate festivalDay(LocalDateTime at) {
        return at.minusHours(DAY_STARTS_AT_HOUR).toLocalDate();
    }

    /** No hours = always open. closesAt before opensAt means after midnight. */
    static boolean isOpen(LocalTime opensAt, LocalTime closesAt, LocalTime now) {
        if (opensAt == null || closesAt == null) {
            return true;
        }
        boolean opened = !now.isBefore(opensAt);
        boolean notClosed = now.isBefore(closesAt);
        return opensAt.isBefore(closesAt) ? opened && notClosed : opened || notClosed;
    }

    static boolean isAccurate(double accuracyMeters) {
        return accuracyMeters <= MAX_ACCURACY_METERS;
    }

    static boolean isClose(double distanceMeters, int radiusMeters, double accuracyMeters) {
        return distanceMeters <= radiusMeters + Math.min(accuracyMeters, MAX_ALLOWED_ERROR_METERS);
    }
}
