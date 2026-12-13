package com.recapplease.recap;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * {@code FestivalCard} from the data contract: the festival ID as the fan's phone showed it in the recap.
 * Only its owner gets it back. Shares and a distance, never a time or a place.
 *
 * @param nickname which of the nicknames the fan stopped at
 * @param raw what the stats were measured as, so that another phone shows the same card; null when there were no clips
 */
record FestivalCard(@NotBlank @Size(max = 60) String name,
        @NotNull @Pattern(regexp = "Wolf|Lion|Tiger|Cheetah") String animal,
        @NotBlank @Size(max = 120) String from,
        @NotEmpty @Size(max = 6) List<@NotNull @Valid Stat> stats,
        @Valid Rank rank,
        @Min(0) @Max(5) int nickname,
        @Valid Raw raw) {

    record Stat(@NotNull @Pattern(regexp = "lateNight|headliners|frontRow|distance|loyalty|allDays") String key,
            @NotBlank @Size(max = 30) String label,
            @DecimalMin("0") @DecimalMax("100") double value, @NotBlank @Size(max = 20) String text) {
    }

    record Rank(@NotNull @Pattern(regexp = "Bronze|Silver|Gold|Platinum|Diamond|Legendary|Mythic") String tier,
            @Min(1) @Max(100) int topPercent) {
    }

    /** A stat that could not be measured is left out. distance in km. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Raw(@DecimalMin("0") @DecimalMax("1") Double lateNight, @DecimalMin("0") @DecimalMax("1") Double headliners,
            @DecimalMin("0") @DecimalMax("1") Double frontRow, @DecimalMin("0") @DecimalMax("500") Double distance) {
    }
}
