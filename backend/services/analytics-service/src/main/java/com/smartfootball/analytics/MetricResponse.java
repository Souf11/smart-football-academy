package com.smartfootball.analytics;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record MetricResponse(UUID id, UUID teamId, String metric, BigDecimal value, Instant recordedAt) {
    static MetricResponse from(TeamMetric metric) {
        return new MetricResponse(metric.id, metric.teamId, metric.metric, metric.value, metric.recordedAt);
    }
}
