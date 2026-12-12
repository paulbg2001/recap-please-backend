package com.recapplease.raffle;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RaffleEntryRepository extends JpaRepository<RaffleEntry, Long> {

    Optional<RaffleEntry> findByWalletId(String walletId);

    boolean existsByWalletId(String walletId);

    @Modifying
    @Query("delete from RaffleEntry e where e.simulated = true")
    void deleteSimulated();
}
