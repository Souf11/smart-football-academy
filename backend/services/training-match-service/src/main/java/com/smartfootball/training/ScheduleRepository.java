package com.smartfootball.training;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduleRepository extends JpaRepository<ScheduledActivity, UUID> {
    Optional<ScheduledActivity> findByIdAndType(UUID id, ActivityType type);
    Page<ScheduledActivity> findAllByType(ActivityType type, Pageable pageable);
    Page<ScheduledActivity> findAllByTypeAndTeamId(ActivityType type, UUID teamId, Pageable pageable);
}
