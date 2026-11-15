package com.smartfootball.medical;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "training_loads")
class TrainingLoad extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    @Column(nullable = false) private UUID sessionId;
    @Column(nullable = false) private LocalDate trainedOn;
    @Column(nullable = false) private int durationMinutes;
    @Column(nullable = false) private int perceivedExertion;
    @Column(nullable = false, length = 255) private String recordedBy;
}
