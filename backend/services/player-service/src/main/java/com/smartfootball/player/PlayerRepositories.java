package com.smartfootball.player;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.time.LocalDate;
import java.util.UUID;

interface PlayerRepository extends JpaRepository<PlayerEntity, UUID>, JpaSpecificationExecutor<PlayerEntity> {
    @org.springframework.data.jpa.repository.Query("select distinct p.id from PlayerEntity p where p.teamId = :teamId or exists (select m.id from PlayerTeamMembership m where m.playerId = p.id and m.teamId = :teamId and m.academyId = p.academyId)")
    java.util.List<UUID> rosterIds(@org.springframework.data.repository.query.Param("teamId") UUID teamId);
}
interface PlayerTeamMembershipRepository extends JpaRepository<PlayerTeamMembership, UUID> {
    java.util.List<PlayerTeamMembership> findByPlayerIdOrderByTeamId(UUID playerId);
    java.util.List<PlayerTeamMembership> findByPlayerIdIn(java.util.Collection<UUID> playerIds);
    java.util.Optional<PlayerTeamMembership> findByPlayerIdAndTeamId(UUID playerId, UUID teamId);
    long countByPlayerId(UUID playerId);
}
interface GuardianRepository extends JpaRepository<Guardian, UUID> {
    Page<Guardian> findByPlayerId(UUID playerId, Pageable page);
    boolean existsByPlayerIdAndSubject(UUID playerId, String subject);
}
interface ConsentRepository extends JpaRepository<Consent, UUID> {
    Page<Consent> findByPlayerId(UUID playerId, Pageable page);
    java.util.Optional<Consent> findFirstByPlayerIdAndPurposeOrderByRecordedAtDesc(UUID playerId, String purpose);
}
interface PlayerDocumentRepository extends JpaRepository<PlayerDocument, UUID> {
    Page<PlayerDocument> findByPlayerId(UUID playerId, Pageable page);
    Page<PlayerDocument> findByExpiresOnBetween(LocalDate from, LocalDate to, Pageable page);
    @org.springframework.data.jpa.repository.Query("select count(d) from PlayerDocument d where d.playerId = :playerId and d.type = :type and d.scanStatus = 'CLEAN' and (d.expiresOn is null or d.expiresOn >= :today)")
    long validDocuments(@org.springframework.data.repository.query.Param("playerId") UUID playerId,
                        @org.springframework.data.repository.query.Param("type") String type,
                        @org.springframework.data.repository.query.Param("today") LocalDate today);
}
interface PhysicalMeasurementRepository extends JpaRepository<PhysicalMeasurement, UUID> {
    Page<PhysicalMeasurement> findByPlayerId(UUID playerId, Pageable page);
}
interface EvaluationCriterionRepository extends JpaRepository<EvaluationCriterion, UUID> {}
interface PlayerEvaluationRepository extends JpaRepository<PlayerEvaluation, UUID> {
    Page<PlayerEvaluation> findByPlayerId(UUID playerId, Pageable page);
}
