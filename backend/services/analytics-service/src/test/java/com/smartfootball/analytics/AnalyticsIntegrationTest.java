package com.smartfootball.analytics;

import tools.jackson.databind.ObjectMapper;
import com.smartfootball.common.tenant.TenantContext;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:analytics-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.driver-class-name=org.h2.Driver",
    "sfa.messaging.dispatch-enabled=false", "sfa.analysis.result-listener-enabled=false",
    "sfa.security.require-staff-mfa=false", "spring.rabbitmq.listener.simple.auto-startup=false"
})
@AutoConfigureMockMvc
class AnalyticsIntegrationTest {
    @Autowired AnalyticsService service;
    @Autowired AnalysisRequestRepository requests;
    @Autowired PlayerReportRepository reports;
    @Autowired AnalysisRunRepository runs;
    @Autowired TransactionTemplate transaction;
    @Autowired ObjectMapper mapper;
    @Autowired MockMvc mvc;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean ReportConsentClient consent;
    private final UUID academy = UUID.randomUUID(), team = UUID.randomUUID(), player = UUID.randomUUID();
    private RequestPostProcessor actor(String role) {
        return jwt().jwt(j -> j.subject("test-user").claim("academy_id", academy.toString())
                .claim("team_ids", List.of(team.toString())).claim("player_ids", List.of(player.toString())))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
    private AnalyticsDtos.Completion event() {
        return TenantContext.withTenant(academy, () -> transaction.execute(ignored -> {
            AnalysisRequest request = new AnalysisRequest(); request.videoId = UUID.randomUUID(); request.teamId = team;
            request.title = "U15 match"; request.category = "U15"; request.requestedAt = Instant.now().minusSeconds(60);
            requests.saveAndFlush(request);
            var metrics = new AnalyticsDtos.PlayerResult("track-7", player, 7, "Player 7", 4.5, 12, 23.1, 33, 2,
                    51.0, 0.91, List.of(new AnalyticsDtos.HeatZone(50, 30, 0.7)), "Measured match summary",
                    6.2, 0.8, 1800.0, "A", "#1a2b3c", "aGVsbG8=", List.of(List.of(0, 100, 200, 10, 20), List.of(2, 104, 201, 10, 20)));
            return new AnalyticsDtos.Completion(1, UUID.randomUUID(), academy, "analysis.completed",
                    request.getId(), request.videoId, team, Instant.now(), "test-pipeline-1", true, 1800.0, 1800.0, List.of(metrics));
        }));
    }
    private UUID ingest(AnalyticsDtos.Completion event) {
        return TenantContext.withTenant(academy, () -> {
            service.ingest(event);
            return transaction.execute(ignored -> reports.findByPlayerId(player, org.springframework.data.domain.PageRequest.of(0, 20)).getContent().getFirst().getId());
        });
    }
    @Test void duplicateResultIsIdempotentAndUnreviewedReportIsHiddenFromFamily() throws Exception {
        var event = event(); UUID id = ingest(event);
        TenantContext.runAs(academy, () -> service.ingest(event));
        TenantContext.runAs(academy, () -> assertThat(reports.count()).isEqualTo(1));
        mvc.perform(get("/api/v1/analytics/reports/{id}", id).with(actor("PARENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/analytics/reports/{id}", id).with(actor("COACH")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewedByCoach").value(false));
    }
    @Test void onlyCoachOrTechnicalDirectorCanPublishReportAndOptimisticVersionIsChecked() throws Exception {
        when(consent.allowed(player)).thenReturn(true);
        UUID id = ingest(event());
        mvc.perform(post("/api/v1/analytics/reports/{id}/review", id).with(actor("ADMIN"))
                .contentType("application/json").content("{\"expectedVersion\":0}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/analytics/reports/{id}/review", id).with(actor("COACH"))
                .contentType("application/json").content("{\"expectedVersion\":5}")).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/analytics/reports/{id}/review", id).with(actor("COACH"))
                .contentType("application/json").content("{\"expectedVersion\":0}")).andExpect(status().isConflict());
        mvc.perform(put("/api/v1/analytics/reports/{id}/identification", id).with(actor("COACH"))
                .contentType("application/json").content(mapper.writeValueAsBytes(new AnalyticsDtos.Identification(player, 7, "Player 7", 0))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.identificationValidated").value(true));
        mvc.perform(post("/api/v1/analytics/reports/{id}/review", id).with(actor("COACH"))
                .contentType("application/json").content("{\"expectedVersion\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewedByCoach").value(true));
        mvc.perform(get("/api/v1/analytics/reports/{id}", id).with(actor("PARENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stats.playerId").value(player.toString()));
    }
    @Test void unknownJobOrMismatchedScopeCannotCreateReport() {
        var good = event();
        var invalid = new AnalyticsDtos.Completion(1, UUID.randomUUID(), academy, "analysis.completed",
                good.jobId(), UUID.randomUUID(), team, good.completedAt(), "test-pipeline-1", true, 1.0, 1.0, good.players());
        TenantContext.runAs(academy, () -> assertThatThrownBy(() -> service.ingest(invalid))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("scope"));
        var unknown = new AnalyticsDtos.Completion(1, UUID.randomUUID(), academy, "analysis.completed",
                UUID.randomUUID(), good.videoId(), team, good.completedAt(), "test-pipeline-1", true, 1.0, 1.0, good.players());
        TenantContext.runAs(academy, () -> assertThatThrownBy(() -> service.ingest(unknown))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("known"));
    }
    @Test void anotherTenantCannotRetrieveReportEvenWithSameTeamAndPlayerClaims() throws Exception {
        UUID id = ingest(event());
        mvc.perform(get("/api/v1/analytics/reports/{id}", id)
                .with(jwt().jwt(j -> j.subject("other").claim("academy_id", UUID.randomUUID().toString())
                        .claim("team_ids", List.of(team.toString())).claim("player_ids", List.of(player.toString())))
                        .authorities(new SimpleGrantedAuthority("ROLE_COACH"))))
                .andExpect(status().isForbidden());
    }
    @Test void tracksAreServedToTeamStaffOnlyAndLeftOutOfReports() throws Exception {
        var event = event(); UUID id = ingest(event);
        mvc.perform(get("/api/v1/analytics/jobs/{id}/tracks", event.jobId()).with(actor("COACH")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].reportId").value(id.toString()))
                .andExpect(jsonPath("$[0].points[1][1]").value(104));
        mvc.perform(get("/api/v1/analytics/jobs/{id}/tracks", event.jobId()).with(actor("PARENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/analytics/jobs/{id}/tracks", event.jobId())
                .with(jwt().jwt(j -> j.subject("other").claim("academy_id", UUID.randomUUID().toString())
                        .claim("team_ids", List.of(team.toString()))).authorities(new SimpleGrantedAuthority("ROLE_COACH"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/analytics/reports/{id}", id).with(actor("COACH")))
                .andExpect(jsonPath("$.stats.track").doesNotExist()).andExpect(jsonPath("$.stats.teamGroup").value("A"))
                .andExpect(jsonPath("$.calibrated").value(true));
    }
    @Test void metricsThatWereNotMeasuredStayEmpty() throws Exception {
        var json = (tools.jackson.databind.node.ObjectNode) mapper.valueToTree(event());
        var stats = (tools.jackson.databind.node.ObjectNode) json.path("players").get(0);
        List.of("distanceKm", "sprints", "topSpeedKmh", "passes", "shots", "teamPossessionPct").forEach(stats::putNull);
        UUID id = ingest(mapper.treeToValue(json, AnalyticsDtos.Completion.class));
        mvc.perform(get("/api/v1/analytics/reports/{id}", id).with(actor("COACH"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.passes").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.stats.distanceKm").value(org.hamcrest.Matchers.nullValue()));
        var pdf = mvc.perform(get("/api/v1/analytics/reports/{id}/export", id).with(actor("COACH")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(document)).contains("Not measured");
        }
    }
    @Test void onePlayerCannotBeAssignedToTwoTracksOfTheSameAnalysis() throws Exception {
        var original = event(); UUID other = UUID.randomUUID(); var p = original.players().getFirst();
        var second = new AnalyticsDtos.PlayerResult("track-8", other, 8, "Player 8", 1.0, 0, 9.0, null, null, null, 0.8,
                List.of(), "", null, null, null, null, null, null, null);
        ingest(new AnalyticsDtos.Completion(1, original.eventId(), academy, original.type(), original.jobId(), original.videoId(),
                team, original.completedAt(), "m", true, 1.0, 1.0, List.of(p, second)));
        UUID secondReport = TenantContext.withTenant(academy, () -> reports.findByPlayerId(other,
                org.springframework.data.domain.PageRequest.of(0, 1)).getContent().getFirst().getId());
        mvc.perform(put("/api/v1/analytics/reports/{id}/identification", secondReport).with(actor("COACH"))
                .contentType("application/json").content(mapper.writeValueAsBytes(new AnalyticsDtos.Identification(player, 7, "Player 7", 0))))
                .andExpect(status().isConflict());
    }
    @Test void unconfiguredExternalProviderReturnsServiceUnavailable() throws Exception {
        mvc.perform(get("/api/v1/analytics/football/fixtures").param("league", "200").param("season", "2026").with(actor("COACH")))
                .andExpect(status().isServiceUnavailable());
    }
    @Test void thresholdsAreVersionedValidatedAndIsolatedPerAcademy() throws Exception {
        mvc.perform(put("/api/v1/analytics/thresholds/U15").with(actor("COACH"))
                .contentType("application/json").content("{\"sprintKmh\":22,\"highIntensityKmh\":16}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/analytics/thresholds/U15").with(actor("ADMIN"))
                .contentType("application/json").content("{\"sprintKmh\":22,\"highIntensityKmh\":16}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        mvc.perform(put("/api/v1/analytics/thresholds/U15").with(actor("TECHNICAL_DIRECTOR"))
                .contentType("application/json").content("{\"sprintKmh\":10,\"highIntensityKmh\":20,\"expectedVersion\":0}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/analytics/thresholds/U15").with(actor("ADMIN"))
                .contentType("application/json").content("{\"sprintKmh\":23,\"highIntensityKmh\":17,\"expectedVersion\":99}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v1/analytics/thresholds/U15")
                .with(jwt().jwt(j -> j.claim("academy_id", UUID.randomUUID().toString())).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
    }
    @Test void progressionAndSimilarityUseOnlyMeasuredReviewedReports() throws Exception {
        when(consent.allowed(player)).thenReturn(true);
        var original = event(); UUID peerId = UUID.randomUUID();
        var peer = new AnalyticsDtos.PlayerResult("track-peer", peerId, 8, "Player 8", 4.6, 13, 24.0,
                34, 2, 51.0, 0.9, List.of(), "Measured peer summary",
                null, null, null, null, null, null, null);
        var pair = new AnalyticsDtos.Completion(original.schemaVersion(), original.eventId(), academy, original.type(), original.jobId(),
                original.videoId(), team, original.completedAt(), original.modelVersion(), true, 1.0, 1.0, List.of(original.players().getFirst(), peer));
        ingest(pair);
        mvc.perform(get("/api/v1/analytics/teams/{teamId}/similarity", team).param("playerId", player.toString()).with(actor("COACH")))
                .andExpect(status().isNotFound());
        var ids = TenantContext.withTenant(academy, () -> reports.findByRunTeamId(team,
                org.springframework.data.domain.PageRequest.of(0, 20)).stream().map(r -> Map.entry(r.getId(), r.playerId)).toList());
        for (var id : ids) {
            mvc.perform(put("/api/v1/analytics/reports/{id}/identification", id.getKey()).with(actor("COACH"))
                    .contentType("application/json").content(mapper.writeValueAsBytes(new AnalyticsDtos.Identification(id.getValue(), 7, "Validated player", 0))))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/v1/analytics/reports/{id}/review", id.getKey()).with(actor("COACH"))
                    .contentType("application/json").content("{\"expectedVersion\":1}")).andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/analytics/players/{id}/progression", player).with(actor("PARENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].distanceKm").value(4.5));
        mvc.perform(get("/api/v1/analytics/teams/{teamId}/similarity", team).param("playerId", player.toString()).with(actor("COACH")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].playerId").value(peerId.toString()));
        when(consent.allowed(player)).thenReturn(false);
        mvc.perform(get("/api/v1/analytics/players/{id}/progression", player).with(actor("PARENT"))).andExpect(status().isForbidden());
    }
    @Test void reportExportsProduceRealDocumentsAndEnforceReviewTenantAndConsentGates() throws Exception {
        UUID id = ingest(event());
        when(consent.allowed(player)).thenReturn(true);
        mvc.perform(get("/api/v1/analytics/reports/{id}/export", id).param("format", "pdf").with(actor("PARENT")))
                .andExpect(status().isForbidden());
        var pdf = mvc.perform(get("/api/v1/analytics/reports/{id}/export", id).param("format", "pdf").with(actor("COACH")))
                .andExpect(status().isOk()).andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("report-" + id + ".pdf")))
                .andReturn().getResponse().getContentAsByteArray();
        try (var document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(document))
                    .contains("test-pipeline-1", "23.1", "0.91");
        }
        mvc.perform(put("/api/v1/analytics/reports/{id}/identification", id).with(actor("COACH"))
                .contentType("application/json").content(mapper.writeValueAsBytes(new AnalyticsDtos.Identification(player, 7, "Player 7", 0))))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/analytics/reports/{id}/review", id).with(actor("COACH"))
                .contentType("application/json").content("{\"expectedVersion\":1}")).andExpect(status().isOk());
        var excel = mvc.perform(get("/api/v1/analytics/reports/{id}/export", id).param("format", "xlsx").with(actor("PARENT")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(excel))) {
            Map<String, String> fields = new HashMap<>();
            workbook.getSheetAt(0).forEach(row -> fields.put(row.getCell(0).getStringCellValue(), row.getCell(1).getStringCellValue()));
            assertThat(fields).containsEntry("Model version", "test-pipeline-1")
                    .containsEntry("Distance (km)", "4.5").containsEntry("Confidence (0-1)", "0.91");
        }
        mvc.perform(get("/api/v1/analytics/reports/{id}/export", id).param("format", "xlsx")
                .with(jwt().jwt(j -> j.claim("academy_id", UUID.randomUUID().toString()).claim("team_ids", List.of(team.toString())))
                        .authorities(new SimpleGrantedAuthority("ROLE_COACH"))))
                .andExpect(status().isForbidden());
        when(consent.allowed(player)).thenReturn(false);
        mvc.perform(get("/api/v1/analytics/reports/{id}/export", id).param("format", "xlsx").with(actor("PARENT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/analytics/reports/{id}/export", id).param("format", "html").with(actor("COACH")))
                .andExpect(status().isBadRequest());
    }
    @Autowired jakarta.validation.Validator validator;
    @Autowired com.smartfootball.common.tenant.TenantOperations tenants;
    private void receive(String json) {
        new AnalyticsResultListener(mapper, validator, requests, service, transaction, tenants)
                .receive(new org.springframework.amqp.core.Message(json.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    @Test void workerEventsBecomeOneReportPerPlayerEvenWhenDeliveredTwice() {
        UUID job = UUID.randomUUID(), video = UUID.randomUUID(); Instant now = Instant.now();
        String ids = "\"schemaVersion\":1,\"academyId\":\"%s\",\"jobId\":\"%s\",\"videoId\":\"%s\",\"teamId\":\"%s\"".formatted(academy, job, video, team);
        String requested = "{" + ids + ",\"eventId\":\"" + job + "\",\"type\":\"analysis.requested\",\"title\":\"Match\",\"category\":\"U15\",\"createdAt\":\"" + now.minusSeconds(60) + "\"}";
        String completed = "{" + ids + ",\"eventId\":\"" + UUID.randomUUID() + "\",\"type\":\"analysis.completed\",\"completedAt\":\"" + now + "\",\"modelVersion\":\"m1\",\"addedLater\":true,"
                + "\"players\":[{\"trackingId\":\"track-1\",\"playerId\":\"" + player + "\",\"jerseyNumber\":9,\"playerName\":\"Joueur 9\",\"distanceKm\":0.05,\"sprints\":0,\"topSpeedKmh\":13.7,\"confidence\":0.4,\"heatZones\":[],\"aiSummary\":\"\"}]}";
        receive(requested); receive(requested); receive(completed); receive(completed);
        TenantContext.runAs(academy, () -> transaction.executeWithoutResult(ignored -> {
            assertThat(requests.findById(job).orElseThrow().title).isEqualTo("Match");
            assertThat(reports.findByPlayerId(player, org.springframework.data.domain.PageRequest.of(0, 5)).getContent()).singleElement()
                    .satisfies(report -> assertThat(report.topSpeedKmh).isEqualTo(13.7));
        }));
    }
    @Test void malformedWorkerEventsGoToTheDeadLetterQueueInsteadOfBeingRetried() {
        String tenant = "\"academyId\":\"" + academy + "\"";
        for (String json : List.of("not json", "{}", "{" + tenant + "}", "{" + tenant + ",\"schemaVersion\":2}",
                "{" + tenant + ",\"schemaVersion\":1,\"type\":\"unknown\"}", "{" + tenant + ",\"schemaVersion\":1,\"type\":\"analysis.completed\",\"players\":\"x\"}",
                "{" + tenant + ",\"schemaVersion\":1,\"type\":\"analysis.completed\"}"))
            assertThatThrownBy(() -> receive(json)).as(json).isInstanceOf(org.springframework.amqp.AmqpRejectAndDontRequeueException.class);
    }
}
