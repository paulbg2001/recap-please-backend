package com.recapplease.recap;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RecapImageRepository extends JpaRepository<RecapImage, String> {

    @Modifying
    @Query("delete from RecapImage x where x.recapId in (select r.id from SavedRecap r where r.simulated = true)")
    void deleteSimulated();
}
