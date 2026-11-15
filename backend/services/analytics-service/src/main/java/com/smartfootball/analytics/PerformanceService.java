package com.smartfootball.analytics;

import com.smartfootball.common.api.*;
import com.smartfootball.common.messaging.EventPublisher;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PerformanceService {
    public record ThresholdInput(@DecimalMin("0.1") @DecimalMax("60") double sprintKmh,
            @DecimalMin("0.1") @DecimalMax("60") double highIntensityKmh, @PositiveOrZero Long expectedVersion) {}
    public record ThresholdView(String category, double sprintKmh, double highIntensityKmh, long version) {}
    public record ProgressionPoint(UUID reportId, UUID matchId, Instant completedAt, String modelVersion,
            double distanceKm, int sprints, double topSpeedKmh, int passes, int shots, double confidence) {}
    public record SimilarPlayer(UUID playerId, String playerName, double featureDistance, UUID sourceReportId) {}
    private final CategoryThresholdRepository thresholds;
    private final PlayerReportRepository reports;
    private final EventPublisher events;
    public PerformanceService(CategoryThresholdRepository thresholds, PlayerReportRepository reports, EventPublisher events) {
        this.thresholds = thresholds; this.reports = reports; this.events = events;
    }
    @Transactional(readOnly = true)
    public ThresholdView threshold(String category) {
        return view(thresholds.findByCategory(category).orElseThrow(() -> new NotFoundException("No thresholds configured for this category")));
    }
    @Transactional
    public ThresholdView update(String category, ThresholdInput input) {
        if (input.highIntensityKmh() > input.sprintKmh())
            throw new IllegalArgumentException("The high-intensity threshold cannot exceed the sprint threshold");
        CategoryThreshold entity = thresholds.findByCategory(category).orElseGet(() -> {
            if (input.expectedVersion() != null) throw new ConflictException("Category thresholds do not exist yet");
            var created = new CategoryThreshold(); created.category = category; return created;
        });
        if (entity.getVersion() != null && !entity.getVersion().equals(input.expectedVersion()))
            throw new ConflictException("Thresholds have changed; reload before updating");
        entity.sprintKmh = input.sprintKmh(); entity.highIntensityKmh = input.highIntensityKmh();
        thresholds.saveAndFlush(entity);
        events.publish("analytics.thresholds.updated", Map.of("category", category,
                "sprintKmh", entity.sprintKmh, "highIntensityKmh", entity.highIntensityKmh, "thresholdVersion", entity.getVersion()));
        return view(entity);
    }
    @Transactional(readOnly = true)
    public Page<ProgressionPoint> progression(UUID playerId, Pageable page) {
        return reports.findByPlayerIdAndReviewedAtIsNotNull(playerId, page).map(r ->
                new ProgressionPoint(r.getId(), r.run.getMatchId(), r.run.getCompletedAt(), r.run.getModelVersion(),
                        r.distanceKm, r.sprints, r.topSpeedKmh, r.passes, r.shots, r.confidence));
    }
    @Transactional(readOnly = true)
    public List<SimilarPlayer> similar(UUID teamId, UUID playerId, int limit) {
        // Bound work and memory: latest reviewed report per player from at most 500 team reports.
        var samples = reports.findByRunTeamIdAndReviewedAtIsNotNull(teamId,
                PageRequest.of(0, 500, Sort.by(Sort.Direction.DESC, "run.completedAt")));
        Map<UUID, PlayerReport> latest = new LinkedHashMap<>();
        samples.forEach(r -> latest.putIfAbsent(r.playerId, r));
        PlayerReport source = latest.get(playerId);
        if (source == null) throw new NotFoundException("No reviewed report found for the reference player in this team");
        return latest.values().stream().filter(r -> !r.playerId.equals(playerId))
                .map(r -> new SimilarPlayer(r.playerId, r.playerName, distance(source, r), r.getId()))
                .sorted(Comparator.comparingDouble(SimilarPlayer::featureDistance).thenComparing(s -> s.playerId().toString()))
                .limit(limit).toList();
    }
    private double distance(PlayerReport a, PlayerReport b) {
        double[] delta = {(a.distanceKm - b.distanceKm) / 30, (a.topSpeedKmh - b.topSpeedKmh) / 60,
                (a.sprints - b.sprints) / 1000.0, (a.passes - b.passes) / 10000.0, (a.shots - b.shots) / 1000.0};
        return Math.sqrt(Arrays.stream(delta).map(x -> x * x).sum());
    }
    private ThresholdView view(CategoryThreshold entity) {
        return new ThresholdView(entity.category, entity.sprintKmh, entity.highIntensityKmh, entity.getVersion());
    }
}
