package com.smartfootball.training;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "training_drills")
class Drill extends com.smartfootball.common.persistence.TenantEntity {
    UUID sessionId;
    @Column(nullable = false, length = 160) String title;
    @Column(nullable = false, length = 4000) String instructions;
    @Column(nullable = false) int durationMinutes;
    @Column(nullable = false) int sequence;
    @Column(length = 12000) String tacticalDiagram;
    protected Drill() {}
}
