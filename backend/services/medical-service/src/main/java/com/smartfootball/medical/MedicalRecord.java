package com.smartfootball.medical;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "medical_records")
class MedicalRecord {
    @Id UUID id;
    @Column(nullable = false) UUID playerId;
    @Column(nullable = false) UUID teamId;
    @Column(nullable = false) LocalDate recordedOn;
    @Column(nullable = false, length = 1000) String summary;

    protected MedicalRecord() { }

    MedicalRecord(CreateMedicalRecord request) {
        id = UUID.randomUUID();
        playerId = request.playerId();
        teamId = request.teamId();
        recordedOn = request.recordedOn();
        summary = request.summary().trim();
    }
}
