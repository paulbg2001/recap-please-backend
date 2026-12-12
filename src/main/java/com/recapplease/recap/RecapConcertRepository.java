package com.recapplease.recap;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RecapConcertRepository extends JpaRepository<RecapConcert, Long> {

    @Modifying
    @Query("delete from RecapConcert x where x.recapId in (select r.id from SavedRecap r where r.simulated = true)")
    void deleteSimulated();

    @Modifying
    @Query("delete from RecapConcert x where x.recapId = :recapId")
    void deleteOf(String recapId);
}
