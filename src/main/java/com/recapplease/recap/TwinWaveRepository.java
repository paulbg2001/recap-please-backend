package com.recapplease.recap;

import org.springframework.data.jpa.repository.JpaRepository;

interface TwinWaveRepository extends JpaRepository<TwinWave, Long> {

    boolean existsByFromFanAndToFan(String fromFan, String toFan);

    int countByToFan(String toFan);
}
