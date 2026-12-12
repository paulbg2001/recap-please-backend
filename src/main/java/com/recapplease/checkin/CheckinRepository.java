package com.recapplease.checkin;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CheckinRepository extends JpaRepository<Checkin, Long> {

    record Total(String walletId, long tokens) {
    }

    @Query("select c.walletId, sum(c.tokens) from Checkin c group by c.walletId")
    List<Total> totals();

    @Query("select distinct c.walletId from Checkin c where c.simulated = true order by c.walletId")
    List<String> simulatedWallets();

    List<Checkin> findByWalletIdOrderByAtAscIdAsc(String walletId);

    boolean existsByWalletIdAndPlaceIdAndFestivalDay(String walletId, long placeId, LocalDate festivalDay);

    long countByWalletIdAndFestivalDay(String walletId, LocalDate festivalDay);

    @Modifying
    @Query("delete from Checkin c where c.simulated = true")
    void deleteSimulated();
}
