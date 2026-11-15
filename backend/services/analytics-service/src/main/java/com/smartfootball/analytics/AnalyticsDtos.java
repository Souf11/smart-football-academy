package com.smartfootball.analytics;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public final class AnalyticsDtos {
    private AnalyticsDtos() {}
    public record HeatZone(@DecimalMin("0") @DecimalMax("100") double x,
                           @DecimalMin("0") @DecimalMax("100") double y,
                           @DecimalMin("0") @DecimalMax("1") double intensity) {}
    public record PlayerResult(@NotBlank @Size(max = 100) String trackingId,
            @NotNull UUID playerId, @Min(1) @Max(99) int jerseyNumber,
            @NotBlank @Size(max = 200) String playerName, @DecimalMin("0") @DecimalMax("30") double distanceKm,
            @Min(0) @Max(1000) int sprints, @DecimalMin("0") @DecimalMax("60") double topSpeedKmh,
            @Min(0) @Max(10000) int passes, @Min(0) @Max(1000) int shots,
            @DecimalMin("0") @DecimalMax("100") double teamPossessionPct,
            @DecimalMin("0") @DecimalMax("1") double confidence,
            @NotNull @Size(max = 5000) List<@NotNull @Valid HeatZone> heatZones,
            @NotNull @Size(max = 10000) String aiSummary) {}
    public record Completion(@Min(1) @Max(1) int schemaVersion, @NotNull UUID eventId, @NotNull UUID academyId,
            @NotBlank @Pattern(regexp = "analysis.completed") String type,
            @NotNull UUID jobId, @NotNull UUID videoId, @NotNull UUID teamId,
            @NotNull Instant completedAt, @NotBlank @Size(max = 200) String modelVersion,
            @NotEmpty @Size(max = 100) List<@NotNull @Valid PlayerResult> players) {}
    public record ReportView(UUID id, UUID jobId, UUID videoId, UUID teamId, UUID matchId,
            String category, String matchLabel, Instant completedAt, boolean reviewedByCoach,
            Instant reviewedAt, boolean identificationValidated, String modelVersion, PlayerResult stats, long version) {}
    public record Identification(@NotNull UUID playerId, @Min(1) @Max(99) int jerseyNumber,
            @NotBlank @Size(max = 200) String playerName, @PositiveOrZero long expectedVersion) {}
    public record Review(@PositiveOrZero long expectedVersion) {}
    public record Dashboard(UUID teamId, long reports, long reviewedReports, long pendingCoachReview) {}
}
