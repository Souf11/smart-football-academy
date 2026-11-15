package com.smartfootball.analytics;

import jakarta.persistence.*;
import com.smartfootball.common.persistence.TenantEntity;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "analysis_request")
class AnalysisRequest extends TenantEntity {
    @Column(nullable = false) UUID videoId;
    @Column(nullable = false) UUID teamId;
    UUID matchId;
    @Column(nullable = false, length = 200) String title;
    @Column(nullable = false, length = 30) String category;
    @Column(nullable = false) Instant requestedAt;
    protected AnalysisRequest() {}
    void assignRequest(UUID jobId, Instant requestedAt) { this.id = jobId; this.requestedAt = requestedAt; }
}
