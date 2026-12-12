package com.recapplease.recap;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RecapConcertRepository extends JpaRepository<RecapConcert, Long> {

    record FanSet(String fan, String recapId, Long slotId) {
    }

    @Query("select c.slotId from RecapConcert c where c.recapId = :recapId")
    List<Long> slotsOf(String recapId);

    /** The sets of real fans who share their stats, without this one, oldest recap first. */
    @Query("""
            select r.accountId, r.id, c.slotId from RecapConcert c join SavedRecap r on r.id = c.recapId
            where r.shareStats = true and r.simulated = false and r.accountId <> :fan
            order by r.createdAt, r.id""")
    List<FanSet> ofOthers(String fan);

    @Modifying
    @Query("delete from RecapConcert x where x.recapId in (select r.id from SavedRecap r where r.simulated = true)")
    void deleteSimulated();

    @Modifying
    @Query("delete from RecapConcert x where x.recapId = :recapId")
    void deleteOf(String recapId);
}
