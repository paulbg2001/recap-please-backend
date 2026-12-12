package com.recapplease.recap;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RecapStatsRepository extends JpaRepository<RecapStats, String> {

    record FanStats(String fan, RecapStats stats) {
    }

    /** Real fans who share their stats, without this one, oldest recap first. */
    @Query("""
            select r.accountId, s from RecapStats s join SavedRecap r on r.id = s.recapId
            where r.shareStats = true and r.simulated = false and r.accountId <> :fan
            order by r.createdAt, r.id""")
    List<FanStats> ofOthers(String fan);
}
