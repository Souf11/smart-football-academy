package com.smartfootball.analytics;

import jakarta.persistence.*;
import com.smartfootball.common.persistence.TenantEntity;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "player_report", uniqueConstraints = @UniqueConstraint(columnNames = {"run_id", "player_id"}))
class PlayerReport extends TenantEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "run_id") AnalysisRun run;
    @Column(nullable = false) UUID playerId;
    @Column(nullable = false, length = 100) String trackingId;
    Instant identificationValidatedAt;
    String identificationValidatedBy;
    @Column(nullable = false) int jerseyNumber;
    @Column(nullable = false, length = 200) String playerName;
    @Column(nullable = false) double distanceKm;
    @Column(nullable = false) int sprints;
    @Column(nullable = false) double topSpeedKmh;
    @Column(nullable = false) int passes;
    @Column(nullable = false) int shots;
    @Column(nullable = false) double teamPossessionPct;
    @Column(nullable = false) double confidence;
    @Column(nullable = false, length = 100000) String heatZonesJson;
    @Column(nullable = false, length = 10000) String aiSummary;
    Instant reviewedAt;
    String reviewedBy;
    protected PlayerReport() {}
}
