package com.smartfootball.medical;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface InjuryRepository extends JpaRepository<Injury, UUID> { Page<Injury> findByPlayerId(UUID playerId, Pageable page); }
interface AvailabilityRepository extends JpaRepository<PlayerAvailability, UUID> { Optional<PlayerAvailability> findByPlayerId(UUID playerId); }
interface TrainingLoadRepository extends JpaRepository<TrainingLoad, UUID> {
    Page<TrainingLoad> findByPlayerId(UUID playerId, Pageable page);
    List<TrainingLoad> findByPlayerIdAndTrainedOnBetween(UUID playerId, LocalDate from, LocalDate to);
}
interface MedicalAuditRepository extends JpaRepository<MedicalAudit, UUID> { Page<MedicalAudit> findByPlayerId(UUID playerId, Pageable page); }
