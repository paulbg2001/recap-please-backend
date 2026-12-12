package com.recapplease.recap;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RecapRepository extends JpaRepository<SavedRecap, String> {

    @Query("select r.sets from SavedRecap r where r.shareStats = true")
    List<Integer> sharedSets();

    @Query("select r.id from SavedRecap r")
    List<String> allIds();

    boolean existsByIdAndSimulatedTrue(String id);

    @Modifying
    @Query("delete from SavedRecap r where r.simulated = true")
    int deleteSimulated();
}
