package com.recapplease.recap;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RecapRepository extends JpaRepository<SavedRecap, String> {

    @Query("select r.sets from SavedRecap r where r.shareStats = true")
    List<Integer> sharedSets();

    @Query("select r.id from SavedRecap r")
    List<String> allIds();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SavedRecap> findLockedById(String id);

    @Query("select r.payload from SavedRecap r where r.accountId = :user order by r.createdAt, r.id")
    List<String> payloadsOf(String user);

    boolean existsByAccountId(String accountId);

    boolean existsByIdAndSimulatedTrue(String id);

    @Modifying
    @Query("delete from SavedRecap r where r.simulated = true")
    int deleteSimulated();
}
