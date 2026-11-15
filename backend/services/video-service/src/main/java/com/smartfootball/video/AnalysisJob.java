package com.smartfootball.video;

import jakarta.persistence.*;
import com.smartfootball.common.persistence.TenantEntity;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "analysis_job")
class AnalysisJob extends TenantEntity {
    enum Status { QUEUED, DISPATCHED, SUCCEEDED, FAILED }
    @Column(nullable = false) UUID videoId;
    @Column(nullable = false) UUID teamId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) Status status;
    @Column(nullable = false) Instant nextAttemptAt;
    Instant dispatchedAt;
    Instant completedAt;
    @Column(nullable = false) int attempts;
    @Column(length = 500) String lastError;
    protected AnalysisJob() {}
}
