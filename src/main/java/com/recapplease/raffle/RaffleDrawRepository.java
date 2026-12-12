package com.recapplease.raffle;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface RaffleDrawRepository extends JpaRepository<RaffleDraw, Long> {

    List<RaffleDraw> findAllByOrderByIdDesc();
}
