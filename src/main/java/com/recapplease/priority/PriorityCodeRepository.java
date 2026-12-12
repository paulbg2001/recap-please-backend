package com.recapplease.priority;

import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PriorityCodeRepository extends JpaRepository<PriorityCode, Long> {

    Optional<PriorityCode> findByAccount(String account);

    boolean existsByCode(String code);

    /** 1 for whoever comes first, 0 for everyone after. */
    @Modifying(clearAutomatically = true)
    @Query("update PriorityCode p set p.usedAt = :now where p.code = :code and p.usedAt is null")
    int use(String code, LocalDateTime now);
}
