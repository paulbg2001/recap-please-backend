package com.recapplease.raffle;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface PrizeRepository extends JpaRepository<Prize, Long> {

    List<Prize> findAllByOrderBySortAscIdAsc();
}
