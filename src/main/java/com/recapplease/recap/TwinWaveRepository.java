package com.recapplease.recap;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface TwinWaveRepository extends JpaRepository<TwinWave, Long> {

    boolean existsByFromFanAndToFan(String fromFan, String toFan);

    Optional<TwinWave> findByFromFanAndToFan(String fromFan, String toFan);

    int countByToFan(String toFan);

    /** Waves to this fan still waiting for an answer, the newest first. */
    List<TwinWave> findByToFanAndStatusOrderByAtDesc(String toFan, TwinWave.Status status);

    /** Every accepted wave this fan is part of, either way. */
    List<TwinWave> findByStatusAndFromFanOrStatusAndToFan(TwinWave.Status status1, String fromFan, TwinWave.Status status2, String toFan);
}
