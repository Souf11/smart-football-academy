package com.smartfootball.analytics;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfootball.common.api.*;
import com.smartfootball.common.security.AccessControl;
import com.smartfootball.common.tenant.TenantContext;
import com.smartfootball.common.messaging.EventPublisher;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {
    private final AnalysisRequestRepository requests;
    private final AnalysisRunRepository runs;
    private final PlayerReportRepository reports;
    private final ObjectMapper mapper;
    private final AccessControl access;
    private final EventPublisher events;
    private final ReportConsentClient consent;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    public AnalyticsService(AnalysisRequestRepository requests, AnalysisRunRepository runs, PlayerReportRepository reports,
            ObjectMapper mapper, AccessControl access, EventPublisher events, ReportConsentClient consent, org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.requests = requests; this.runs = runs; this.reports = reports; this.mapper = mapper;
        this.access = access; this.events = events;
        this.consent = consent;
        this.jdbc = jdbc;
    }
    @Transactional
    public void ingest(AnalyticsDtos.Completion event) {
        if (!TenantContext.requireAcademyId().equals(event.academyId())) throw new IllegalArgumentException("Result academy does not match its broker scope");
        if (runs.existsByJobId(event.jobId()) || runs.existsByEventId(event.eventId())) return;
        AnalysisRequest request = requests.findById(event.jobId())
                .orElseThrow(() -> new IllegalArgumentException("Result has no known analysis request"));
        if (!request.videoId.equals(event.videoId()) || !request.teamId.equals(event.teamId()))
            throw new IllegalArgumentException("Result scope differs from analysis request");
        if (event.completedAt().isBefore(request.requestedAt) || event.completedAt().isAfter(Instant.now().plusSeconds(300)))
            throw new IllegalArgumentException("Invalid result timestamp");
        if (event.players().stream().map(AnalyticsDtos.PlayerResult::playerId).distinct().count() != event.players().size())
            throw new IllegalArgumentException("Duplicate player in result");
        if (event.players().stream().map(AnalyticsDtos.PlayerResult::trackingId).distinct().count() != event.players().size())
            throw new IllegalArgumentException("Duplicate tracking identifier in result");
        AnalysisRun run = new AnalysisRun(); run.eventId = event.eventId();
        run.jobId = request.getId(); run.videoId = request.videoId; run.teamId = request.teamId;
        run.matchId = request.matchId; run.title = request.title; run.category = request.category;
        run.completedAt = event.completedAt(); run.modelVersion = event.modelVersion();
        run.calibrated = event.calibrated(); run.videoSeconds = event.videoSeconds(); run.analysedSeconds = event.analysedSeconds(); runs.save(run);
        for (var player : event.players()) {
            PlayerReport report = new PlayerReport(); report.run = run;
            report.playerId = player.playerId(); report.trackingId = player.trackingId();
            report.jerseyNumber = player.jerseyNumber(); report.playerName = player.playerName();
            report.distanceKm = player.distanceKm(); report.sprints = player.sprints(); report.topSpeedKmh = player.topSpeedKmh();
            report.passes = player.passes(); report.shots = player.shots(); report.teamPossessionPct = player.teamPossessionPct();
            report.confidence = player.confidence(); report.aiSummary = player.aiSummary();
            report.avgSpeedKmh = player.avgSpeedKmh(); report.highIntensityKm = player.highIntensityKm();
            report.observedSeconds = player.observedSeconds(); report.teamGroup = player.teamGroup();
            report.shirtColour = player.shirtColour(); report.thumbnail = player.thumbnail();
            try { report.heatZonesJson = mapper.writeValueAsString(player.heatZones()); }
            catch (Exception ex) { throw new IllegalArgumentException("Invalid heatmap", ex); }
            reports.save(report);
        }
        reports.flush();
        for (var player : event.players()) if (player.track() != null) saveTrack(run.getId(), player);
        events.publish("report.generated", Map.of("jobId", event.jobId(), "teamId", event.teamId(), "reportCount", event.players().size()));
    }
    private void saveTrack(UUID runId, AnalyticsDtos.PlayerResult player) {
        try {
            jdbc.update("update player_report set track_json = ? where run_id = ? and tracking_id = ? and academy_id = ?",
                    mapper.writeValueAsString(player.track()), runId, player.trackingId(), TenantContext.requireAcademyId());
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalArgumentException("Invalid track", ex); }
    }
    /** Positions of every player of one analysis, to draw them over the video. */
    @Transactional(readOnly = true)
    public List<AnalyticsDtos.PlayerTrack> tracks(UUID jobId) {
        return jdbc.query("select p.id, p.track_json from player_report p join analysis_run r on r.id = p.run_id"
                + " where r.job_id = ? and p.academy_id = ? and p.track_json is not null", (row, n) -> {
            try {
                return new AnalyticsDtos.PlayerTrack(row.getObject(1, UUID.class),
                        mapper.readValue(row.getString(2), new TypeReference<List<List<Integer>>>() {}));
            } catch (com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalStateException("Stored track is invalid", ex); }
        }, jobId, TenantContext.requireAcademyId());
    }
    @Transactional(readOnly = true)
    public Page<AnalyticsDtos.ReportView> listTeam(UUID teamId, Pageable page) {
        return reports.findByRunTeamId(teamId, page).map(this::view);
    }
    @Transactional(readOnly = true)
    public Page<AnalyticsDtos.ReportView> listPlayer(UUID playerId, Pageable page) {
        // Family views include only reports explicitly validated by a coach.
        return reports.findByPlayerIdAndReviewedAtIsNotNull(playerId, page).map(this::view);
    }
    @Transactional(readOnly = true)
    public AnalyticsDtos.ReportView get(UUID id) { return view(require(id)); }
    @Transactional
    public AnalyticsDtos.ReportView review(UUID id, AnalyticsDtos.Review review) {
        PlayerReport report = require(id);
        if (report.getVersion() != review.expectedVersion()) throw new ConflictException("Report has changed; reload before reviewing");
        if (report.identificationValidatedAt == null) throw new ConflictException("The coach must validate the tracking-to-player identification before publishing the report");
        if (report.reviewedAt == null) {
            report.reviewedAt = Instant.now(); report.reviewedBy = access.subject();
            events.publish("report.published", Map.of("reportId", id, "playerId", report.playerId,
                    "teamId", report.run.getTeamId(), "subject", access.subject()));
        }
        reports.flush(); return view(report);
    }
    @Transactional
    public AnalyticsDtos.ReportView identify(UUID id, AnalyticsDtos.Identification mapping) {
        PlayerReport report = require(id);
        if (report.getVersion() != mapping.expectedVersion()) throw new ConflictException("Report has changed; reload before identifying the player");
        consent.requireTeamMembership(mapping.playerId(), report.run.getTeamId());
        if (reports.existsByRunIdAndPlayerIdAndIdNot(report.run.getId(), mapping.playerId(), id))
            throw new ConflictException("Ce joueur est déjà associé à un autre suivi de cette analyse");
        UUID previous = report.playerId;
        report.playerId = mapping.playerId(); report.jerseyNumber = mapping.jerseyNumber(); report.playerName = mapping.playerName().trim();
        report.identificationValidatedAt = Instant.now(); report.identificationValidatedBy = access.subject();
        report.reviewedAt = null; report.reviewedBy = null;
        events.publish("analysis.identification.validated", Map.of("reportId", id, "trackingId", report.trackingId,
                "previousPlayerId", previous, "playerId", report.playerId, "subject", access.subject()));
        reports.flush(); return view(report);
    }
    @Transactional(readOnly = true)
    public AnalyticsDtos.Dashboard dashboard(UUID teamId) {
        long total = reports.countByRunTeamId(teamId), reviewed = reports.countByRunTeamIdAndReviewedAtIsNotNull(teamId);
        return new AnalyticsDtos.Dashboard(teamId, total, reviewed, total - reviewed);
    }
    private PlayerReport require(UUID id) { return reports.findDetailedById(id).orElseThrow(() -> new NotFoundException("Report not found")); }
    private AnalyticsDtos.ReportView view(PlayerReport r) {
        try {
            List<AnalyticsDtos.HeatZone> heat = mapper.readValue(r.heatZonesJson, new TypeReference<>() {});
            var player = new AnalyticsDtos.PlayerResult(r.trackingId, r.playerId, r.jerseyNumber, r.playerName, r.distanceKm,
                    r.sprints, r.topSpeedKmh, r.passes, r.shots, r.teamPossessionPct, r.confidence, heat, r.aiSummary,
                    r.avgSpeedKmh, r.highIntensityKm, r.observedSeconds, r.teamGroup, r.shirtColour, r.thumbnail, null);
            return new AnalyticsDtos.ReportView(r.getId(), r.run.getJobId(), r.run.getVideoId(), r.run.getTeamId(), r.run.getMatchId(),
                    r.run.getCategory(), r.run.getTitle(), r.run.getCompletedAt(), r.reviewedAt != null, r.reviewedAt,
                    r.identificationValidatedAt != null, r.run.getModelVersion(), player, r.getVersion(),
                    r.run.calibrated, r.run.videoSeconds, r.run.analysedSeconds);
        } catch (Exception ex) { throw new IllegalStateException("Stored report is invalid", ex); }
    }
}
