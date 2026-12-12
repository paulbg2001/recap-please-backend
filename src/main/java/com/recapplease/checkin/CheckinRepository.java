package com.recapplease.checkin;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CheckinRepository extends JpaRepository<Checkin, Long> {

    List<Checkin> findByWalletIdOrderByAtAscIdAsc(String walletId);

    boolean existsByWalletIdAndPlaceIdAndFestivalDay(String walletId, long placeId, LocalDate festivalDay);

    long countByWalletIdAndFestivalDay(String walletId, LocalDate festivalDay);

    @Modifying
    @Query("delete from Checkin c where c.simulated = true")
    void deleteSimulated();
}
