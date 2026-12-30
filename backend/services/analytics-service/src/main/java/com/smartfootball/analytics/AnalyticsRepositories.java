package com.smartfootball.analytics;

import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

interface AnalysisRequestRepository extends JpaRepository<AnalysisRequest, UUID> {}
interface AnalysisRunRepository extends JpaRepository<AnalysisRun, UUID> {
    boolean existsByJobId(UUID jobId);
    Optional<AnalysisRun> findByJobId(UUID jobId);
    boolean existsByEventId(UUID eventId);
}
interface PlayerReportRepository extends JpaRepository<PlayerReport, UUID> {
    @EntityGraph(attributePaths = "run")
    Page<PlayerReport> findByRunTeamId(UUID teamId, Pageable pageable);
    @EntityGraph(attributePaths = "run")
    Page<PlayerReport> findByRunTeamIdAndReviewedAtIsNotNull(UUID teamId, Pageable pageable);
    @EntityGraph(attributePaths = "run")
    Page<PlayerReport> findByPlayerId(UUID playerId, Pageable pageable);
    @EntityGraph(attributePaths = "run")
    Page<PlayerReport> findByPlayerIdAndReviewedAtIsNotNull(UUID playerId, Pageable pageable);
    @Override @EntityGraph(attributePaths = "run") Optional<PlayerReport> findById(UUID id);
    @Query("select r from PlayerReport r join fetch r.run where r.id = :id")
    Optional<PlayerReport> findDetailedById(@org.springframework.data.repository.query.Param("id") UUID id);
    boolean existsByRunIdAndPlayerIdAndIdNot(UUID runId, UUID playerId, UUID id);
    long countByRunTeamId(UUID teamId);
    long countByRunTeamIdAndReviewedAtIsNotNull(UUID teamId);
}
