package com.smartfootball.analytics;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public final class AnalyticsDtos {
    private AnalyticsDtos() {}
    public record HeatZone(@DecimalMin("0") @DecimalMax("100") double x,
                           @DecimalMin("0") @DecimalMax("100") double y,
                           @DecimalMin("0") @DecimalMax("1") double intensity) {}
    /** A metric that could not be measured is null. */
    public record PlayerResult(@NotBlank @Size(max = 100) String trackingId,
            @NotNull UUID playerId, @Min(1) @Max(99) int jerseyNumber,
            @NotBlank @Size(max = 200) String playerName, @DecimalMin("0") @DecimalMax("30") Double distanceKm,
            @Min(0) @Max(1000) Integer sprints, @DecimalMin("0") @DecimalMax("60") Double topSpeedKmh,
            @Min(0) @Max(10000) Integer passes, @Min(0) @Max(1000) Integer shots,
            @DecimalMin("0") @DecimalMax("100") Double teamPossessionPct,
            @DecimalMin("0") @DecimalMax("1") double confidence,
            @NotNull @Size(max = 5000) List<@NotNull @Valid HeatZone> heatZones,
            @NotNull @Size(max = 10000) String aiSummary,
            @DecimalMin("0") @DecimalMax("60") Double avgSpeedKmh, @DecimalMin("0") @DecimalMax("30") Double highIntensityKm,
            @DecimalMin("0") Double observedSeconds, @Pattern(regexp = "[AB]") String teamGroup,
            @Pattern(regexp = "#[0-9a-f]{6}") String shirtColour,
            @Size(max = 20000) @Pattern(regexp = "[A-Za-z0-9+/=]*") String thumbnail,
            @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
            @Size(max = 2000) List<@NotNull @Size(min = 5, max = 5) List<@NotNull @Min(0) Integer>> track) {}
    /** Points are [tenths of a second, x, y, width, height]; positions are thousandths of the picture. */
    public record PlayerTrack(UUID reportId, List<List<Integer>> points) {}
    public record Completion(@Min(1) @Max(1) int schemaVersion, @NotNull UUID eventId, @NotNull UUID academyId,
            @NotBlank @Pattern(regexp = "analysis.completed") String type,
            @NotNull UUID jobId, @NotNull UUID videoId, @NotNull UUID teamId,
            @NotNull Instant completedAt, @NotBlank @Size(max = 200) String modelVersion,
            Boolean calibrated, @DecimalMin("0") Double videoSeconds, @DecimalMin("0") Double analysedSeconds,
            @NotEmpty @Size(max = 100) List<@NotNull @Valid PlayerResult> players) {}
    public record ReportView(UUID id, UUID jobId, UUID videoId, UUID teamId, UUID matchId,
            String category, String matchLabel, Instant completedAt, boolean reviewedByCoach,
            Instant reviewedAt, boolean identificationValidated, String modelVersion, PlayerResult stats, long version,
            Boolean calibrated, Double videoSeconds, Double analysedSeconds) {}
    public record Identification(@NotNull UUID playerId, @Min(1) @Max(99) int jerseyNumber,
            @NotBlank @Size(max = 200) String playerName, @PositiveOrZero long expectedVersion) {}
    public record Review(@PositiveOrZero long expectedVersion) {}
    public record Dashboard(UUID teamId, long reports, long reviewedReports, long pendingCoachReview) {}
}
