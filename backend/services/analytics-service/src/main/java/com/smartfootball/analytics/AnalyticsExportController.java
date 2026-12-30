package com.smartfootball.analytics;

import com.smartfootball.common.api.ExportWriter;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analytics/reports")
public class AnalyticsExportController {
    private final AnalyticsService analytics;
    public AnalyticsExportController(AnalyticsService analytics) { this.analytics = analytics; }

    @GetMapping("/{id}/export")
    @PreAuthorize("@analyticsAccess.report(#id)")
    public ResponseEntity<byte[]> export(@PathVariable UUID id, @RequestParam(defaultValue = "pdf") String format) {
        AnalyticsDtos.ReportView report = analytics.get(id);
        var stats = report.stats();
        List<List<String>> rows = new ArrayList<>();
        add(rows, "Report ID", report.id());
        add(rows, "Analysis job ID", report.jobId());
        add(rows, "Video ID", report.videoId());
        add(rows, "Team ID", report.teamId());
        if (report.matchId() != null) add(rows, "Match ID", report.matchId());
        add(rows, "Match", report.matchLabel());
        add(rows, "Category", report.category());
        add(rows, "Completed at", report.completedAt());
        add(rows, "Model version", report.modelVersion());
        add(rows, "Identification validated", report.identificationValidated());
        add(rows, "Reviewed by coach", report.reviewedByCoach());
        if (report.reviewedAt() != null) add(rows, "Reviewed at", report.reviewedAt());
        add(rows, "Player ID", stats.playerId());
        add(rows, "Player", stats.playerName());
        add(rows, "Tracking ID", stats.trackingId());
        add(rows, "Jersey number", stats.jerseyNumber());
        add(rows, "Distance (km)", stats.distanceKm());
        add(rows, "Sprints", stats.sprints());
        add(rows, "Top speed (km/h)", stats.topSpeedKmh());
        add(rows, "Average speed (km/h)", stats.avgSpeedKmh());
        add(rows, "High-intensity distance (km)", stats.highIntensityKm());
        add(rows, "Observed time (s)", stats.observedSeconds());
        add(rows, "Passes", stats.passes());
        add(rows, "Shots", stats.shots());
        add(rows, "Team possession (%)", stats.teamPossessionPct());
        add(rows, "Confidence (0-1)", stats.confidence());
        add(rows, "Heatmap point count", stats.heatZones().size());
        add(rows, "AI summary", stats.aiSummary());
        byte[] output = ExportWriter.write(format, "Player performance report", List.of("Field", "Value"), rows);
        MediaType mime = MediaType.parseMediaType(format.equals("pdf") ? "application/pdf"
                : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        return ResponseEntity.ok().contentType(mime).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("report-" + id + "." + format).build().toString())
                .body(output);
    }

    private void add(List<List<String>> rows, String field, Object value) {
        rows.add(List.of(field, value == null ? "Not measured" : value.toString()));
    }
}
