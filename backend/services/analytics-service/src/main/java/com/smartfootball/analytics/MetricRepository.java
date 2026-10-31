package com.smartfootball.analytics;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface MetricRepository extends JpaRepository<TeamMetric, UUID> {
    Page<TeamMetric> findByTeamId(UUID teamId, Pageable pageable);
}
