package com.recapplease.vote;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface VoteRepository extends JpaRepository<Vote, Long> {

    Optional<Vote> findByFan(String fan);
}
