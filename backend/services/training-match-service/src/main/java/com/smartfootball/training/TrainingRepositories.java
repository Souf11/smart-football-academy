package com.smartfootball.training;

import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

interface TrainingSessionRepository extends JpaRepository<TrainingSession, UUID> {
    @Query("select s.status as status, count(s) as total from TrainingSession s where s.teamId = :teamId group by s.status")
    List<SessionStatusCount> countStatuses(UUID teamId);
    @Query("select s from TrainingSession s where s.teamId = :teamId and s.startsAt < :until and s.endsAt > :from order by s.startsAt")
    Page<TrainingSession> findWindow(@Param("teamId") UUID teamId, @Param("from") Instant from, @Param("until") Instant until, Pageable pageable);
    @Query("select count(s) from TrainingSession s where s.teamId = :teamId and s.status <> com.smartfootball.training.SessionStatus.CANCELLED and s.startsAt < :endsAt and s.endsAt > :startsAt")
    long countOverlap(@Param("teamId") UUID teamId, @Param("startsAt") Instant startsAt, @Param("endsAt") Instant endsAt);
    @Query("select count(s) from TrainingSession s where s.teamId = :teamId and s.id <> :exceptId and s.status <> com.smartfootball.training.SessionStatus.CANCELLED and s.startsAt < :endsAt and s.endsAt > :startsAt")
    long countOverlapExcept(UUID teamId,Instant startsAt,Instant endsAt,UUID exceptId);
}
interface DrillRepository extends JpaRepository<Drill, UUID> {
    List<Drill> findBySessionIdOrderBySequence(UUID sessionId);
    Page<Drill> findBySessionIdIsNull(Pageable pageable);
}
interface AttendanceRepository extends JpaRepository<Attendance, UUID> {
    List<Attendance> findBySessionIdOrderByPlayerId(UUID sessionId);
    Optional<Attendance> findBySessionIdAndPlayerId(UUID sessionId, UUID playerId);
    List<Attendance> findBySessionIdOrderByPlayerId(UUID sessionId,Pageable pageable);
    @Query("select a.status as status, count(a) as total from Attendance a, TrainingSession s where a.sessionId = s.id and s.teamId = :teamId and s.status <> com.smartfootball.training.SessionStatus.CANCELLED group by a.status")
    List<AttendanceStatusCount> countStatusesByTeam(UUID teamId);
}
interface SessionStatusCount { SessionStatus getStatus(); long getTotal(); }
interface AttendanceStatusCount { AttendanceStatus getStatus(); long getTotal(); }
interface AttendanceOperationRepository extends JpaRepository<AttendanceOperation,UUID> {
    Optional<AttendanceOperation> findByOperationId(UUID operationId);
}
interface MatchPerformanceRepository extends JpaRepository<MatchPerformance,UUID> {
    List<MatchPerformance> findByMatchIdOrderByPlayerId(UUID matchId);
    void deleteByMatchId(UUID matchId);
}
interface MatchFixtureRepository extends JpaRepository<MatchFixture, UUID> {
    @Query("select m from MatchFixture m where m.teamId = :teamId and m.startsAt < :until and m.endsAt > :from order by m.startsAt")
    Page<MatchFixture> findWindow(@Param("teamId") UUID teamId, @Param("from") Instant from, @Param("until") Instant until, Pageable pageable);
    @Query("select count(m) from MatchFixture m where m.teamId = :teamId and m.status <> com.smartfootball.training.MatchStatus.CANCELLED and m.startsAt < :endsAt and m.endsAt > :startsAt")
    long countOverlap(@Param("teamId") UUID teamId, @Param("startsAt") Instant startsAt, @Param("endsAt") Instant endsAt);
    @Query("select count(m) from MatchFixture m where m.teamId = :teamId and m.id <> :exceptId and m.status <> com.smartfootball.training.MatchStatus.CANCELLED and m.startsAt < :endsAt and m.endsAt > :startsAt")
    long countOverlapExcept(UUID teamId,Instant startsAt,Instant endsAt,UUID exceptId);
}
interface ConvocationRepository extends JpaRepository<Convocation, UUID> {
    List<Convocation> findByMatchIdOrderByPlayerId(UUID matchId);
    Optional<Convocation> findByMatchIdAndPlayerId(UUID matchId, UUID playerId);
    void deleteByMatchId(UUID matchId);
}
interface LineupRepository extends JpaRepository<LineupSlot, UUID> {
    List<LineupSlot> findByMatchIdOrderByJerseyNumber(UUID matchId);
    void deleteByMatchId(UUID matchId);
    void deleteByMatchIdAndPlayerId(UUID matchId,UUID playerId);
}
