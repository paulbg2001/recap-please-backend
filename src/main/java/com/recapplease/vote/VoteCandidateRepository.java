package com.recapplease.vote;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface VoteCandidateRepository extends JpaRepository<VoteCandidate, Long> {

    List<VoteCandidate> findAllByOrderBySortAscIdAsc();
}
