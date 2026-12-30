package com.smartfootball.analytics;

import jakarta.persistence.*;
import com.smartfootball.common.persistence.TenantEntity;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "analysis_run")
class AnalysisRun extends TenantEntity {
    @Column(nullable = false, unique = true) UUID eventId;
    @Column(nullable = false, unique = true) UUID jobId;
    @Column(nullable = false) UUID videoId;
    @Column(nullable = false) UUID teamId;
    UUID matchId;
    @Column(nullable = false, length = 200) String title;
    @Column(nullable = false, length = 30) String category;
    @Column(nullable = false) Instant completedAt;
    @Column(nullable = false, length = 200) String modelVersion;
    Boolean calibrated;
    Double videoSeconds;
    Double analysedSeconds;
    protected AnalysisRun() {}
    public UUID getTeamId() { return teamId; }
    public UUID getJobId() { return jobId; }
    public UUID getVideoId() { return videoId; }
    public UUID getMatchId() { return matchId; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public Instant getCompletedAt() { return completedAt; }
    public String getModelVersion() { return modelVersion; }
}
