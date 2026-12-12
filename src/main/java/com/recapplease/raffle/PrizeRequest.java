package com.recapplease.raffle;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A prize as the organizer sends it. active: true when missing. */
record PrizeRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 500) String description,
        @Size(max = 255) String sponsor,
        @NotNull @Min(1) @Max(1000) Integer quantity,
        Boolean active) {
}
