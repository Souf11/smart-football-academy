package com.smartfootball.video;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

interface AnalysisJobRepository extends JpaRepository<AnalysisJob, UUID> {
    boolean existsByVideoIdAndStatusIn(UUID videoId, Collection<AnalysisJob.Status> statuses);
    Page<AnalysisJob> findByVideoId(UUID videoId, Pageable pageable);
    List<AnalysisJob> findByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
            AnalysisJob.Status status, Instant now, Pageable pageable);
    List<AnalysisJob> findByStatusAndDispatchedAtBeforeOrderByDispatchedAtAsc(
            AnalysisJob.Status status, Instant cutoff, Pageable pageable);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from AnalysisJob j where j.id = :id")
    Optional<AnalysisJob> lockById(@Param("id") UUID id);
}
