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
    Double distanceKm;
    Integer sprints;
    Double topSpeedKmh;
    Integer passes;
    Integer shots;
    Double teamPossessionPct;
    @Column(nullable = false) double confidence;
    @Column(nullable = false, length = 100000) String heatZonesJson;
    @Column(nullable = false, length = 10000) String aiSummary;
    Double avgSpeedKmh;
    Double highIntensityKm;
    Double observedSeconds;
    @Column(length = 1) String teamGroup;
    @Column(length = 7) String shirtColour;
    @Column(length = 20000) String thumbnail;
    Instant reviewedAt;
    String reviewedBy;
    protected PlayerReport() {}
}
