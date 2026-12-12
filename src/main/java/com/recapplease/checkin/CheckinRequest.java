package com.recapplease.checkin;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

record CheckinRequest(
        @NotNull @Pattern(regexp = WalletView.ID_PATTERN) String walletId,
        @NotNull Long placeId,
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng,
        @NotNull @PositiveOrZero Double accuracyMeters) {

    /** Coordinates must not end up in a log by accident. */
    @Override
    public String toString() {
        return "CheckinRequest[placeId=" + placeId + "]";
    }
}
