package com.smartfootball.medical;

import java.time.LocalDate;
import java.util.UUID;

public record MedicalRecordResponse(UUID id, UUID playerId, UUID teamId, LocalDate recordedOn, String summary) {
    static MedicalRecordResponse from(MedicalRecord record) {
        return new MedicalRecordResponse(record.id, record.playerId, record.teamId, record.recordedOn, record.summary);
    }
}
