package com.recapplease.recap;

import java.time.LocalDateTime;

/** The few things a share preview says about a recap. */
public record RecapSummary(String id, String festival, int year, int sets, int totalMinutes,
        LocalDateTime lastPhotoAt) {

    static RecapSummary of(Recap recap) {
        return new RecapSummary(recap.id(), recap.festival().name(), recap.festival().year(),
                recap.concerts().size(), recap.totalMinutes(), recap.latestPhoto().at());
    }
}
