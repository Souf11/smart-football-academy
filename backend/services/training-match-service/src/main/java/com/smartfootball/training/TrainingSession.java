package com.smartfootball.training;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "training_sessions")
class TrainingSession extends com.smartfootball.common.persistence.TenantEntity {
    @Column(nullable = false) UUID teamId;
    UUID facilityId;
    @Column(nullable = false, length = 160) String title;
    @Column(nullable = false, length = 200) String location;
    @Column(nullable = false) Instant startsAt;
    @Column(nullable = false) Instant endsAt;
    @Enumerated(EnumType.STRING) @Column(nullable = false) SessionStatus status = SessionStatus.SCHEDULED;
    protected TrainingSession() {}
}

enum SessionStatus { SCHEDULED, COMPLETED, CANCELLED }
