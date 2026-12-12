package com.recapplease.recap;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RecapEventRepository extends JpaRepository<RecapEvent, Long> {

    boolean existsByRecapIdAndType(String recapId, RecapEventType type);

    @Modifying
    @Query("delete from RecapEvent x where x.recapId in (select r.id from SavedRecap r where r.simulated = true)")
    void deleteSimulated();
}
