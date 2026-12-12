package com.recapplease.raffle;

import org.springframework.data.jpa.repository.JpaRepository;

interface RaffleSettingsRepository extends JpaRepository<RaffleSettings, Long> {
}
