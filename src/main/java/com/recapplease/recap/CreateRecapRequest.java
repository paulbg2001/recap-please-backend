package com.recapplease.recap;

import com.recapplease.matching.PhotoPoint;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/**
 * choices: photo id to slot id, for AMBIGUOUS photos. shareStats: true when left out.
 * accountId: one of the demo accounts (N6); null for guests.
 * The contract's walletId is ignored until N8.
 */
record CreateRecapRequest(
        @NotNull @Size(max = PhotoPoint.MAX_PER_REQUEST) List<@NotNull @Valid PhotoPoint> photos,
        Map<String, Long> choices, Boolean shareStats, Integer night, @Size(max = 255) String accountId) {

    CreateRecapRequest {
        choices = choices == null ? Map.of() : choices;
        shareStats = shareStats == null || shareStats;
    }
}
