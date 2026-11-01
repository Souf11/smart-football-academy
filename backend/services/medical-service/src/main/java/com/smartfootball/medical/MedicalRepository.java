package com.smartfootball.medical;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface MedicalRepository extends JpaRepository<MedicalRecord, UUID> {
    Page<MedicalRecord> findByPlayerIdAndTeamId(UUID playerId, UUID teamId, Pageable pageable);
}
