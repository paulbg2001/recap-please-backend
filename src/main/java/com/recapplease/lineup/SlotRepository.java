package com.recapplease.lineup;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SlotRepository extends JpaRepository<Slot, Long> {

    long countByStageId(Long stageId);
}
