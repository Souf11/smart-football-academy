package com.smartfootball.analytics;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "team_metrics")
class TeamMetric {
    @Id
    UUID id;
    @Column(nullable = false)
    UUID teamId;
    @Column(nullable = false, length = 100)
    String metric;
    @Column(nullable = false, precision = 18, scale = 6)
    BigDecimal value;
    @Column(nullable = false)
    Instant recordedAt;

    protected TeamMetric() { }

    TeamMetric(CreateMetricRequest request) {
        id = UUID.randomUUID();
        teamId = request.teamId();
        metric = request.metric().trim();
        value = request.value();
        recordedAt = request.recordedAt();
    }
}
