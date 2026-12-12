package com.recapplease.recap;

import org.springframework.data.jpa.repository.JpaRepository;

interface RecapEventRepository extends JpaRepository<RecapEvent, Long> {
}
