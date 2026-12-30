package com.smartfootball.video;

import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.time.Duration;
import java.time.Instant;
import com.smartfootball.common.tenant.TenantContext;
import com.smartfootball.common.tenant.TenantOperations;
import com.smartfootball.common.messaging.EventPublisher;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:video-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.driver-class-name=org.h2.Driver",
    "sfa.messaging.dispatch-enabled=false", "sfa.analysis.dispatch-enabled=false",
    "sfa.analysis.result-listener-enabled=false", "sfa.storage.retention-enabled=false",
    "sfa.security.require-staff-mfa=false", "spring.rabbitmq.listener.simple.auto-startup=false"
})
@AutoConfigureMockMvc
class VideoApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockitoBean VideoStorage storage;
    @MockitoBean PlayerConsentClient consent;
    @MockitoBean JwtDecoder decoder;
    @Autowired RetentionPolicyService policy;
    @Autowired VideoRepository videos;
    @Autowired AnalysisJobRepository jobs;
    @Autowired TransactionTemplate transaction;
    @Autowired EventPublisher events;
    @Autowired JdbcTemplate jdbc;
    private final UUID academy = UUID.randomUUID(), team = UUID.randomUUID();
    private RequestPostProcessor coach(UUID tenant, UUID teamId) {
        return jwt().jwt(j -> j.subject("coach").claim("academy_id", tenant.toString())
                .claim("team_ids", List.of(teamId.toString())))
                .authorities(new SimpleGrantedAuthority("ROLE_COACH"));
    }
    private UUID upload() throws Exception {
        byte[] bytes = new byte[] {0,0,0,12,'f','t','y','p','i','s','o','m'};
        var metadata = new MockMultipartFile("metadata", "metadata.json", "application/json",
                mapper.writeValueAsBytes(new VideoDtos.UploadMetadata(team, null, "U15 training", "U15", null)));
        var file = new MockMultipartFile("file", "../unsafe.mp4", "video/mp4", bytes);
        var result = mvc.perform(multipart("/api/v1/videos").file(metadata).file(file).with(coach(academy, team)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.sizeBytes").value(12))
                .andReturn();
        return UUID.fromString(mapper.readTree(result.getResponse().getContentAsString()).path("id").asString(""));
    }
    @Test void uploadPersistsAndQueuesExactlyOnePendingAnalysis() throws Exception {
        UUID id = upload();
        mvc.perform(get("/api/v1/videos/{id}/jobs", id).with(coach(academy, team)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].status").value("QUEUED"))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(post("/api/v1/videos/{id}/analysis", id).with(coach(academy, team)))
                .andExpect(status().isConflict());
        verify(storage).put(argThat(key -> key.startsWith(academy + "/")), any(), eq(12L), eq("video/mp4"));
    }
    @Test void spoofedMimeIsRejectedBeforeObjectStorage() throws Exception {
        var metadata = new MockMultipartFile("metadata", "metadata.json", "application/json",
                mapper.writeValueAsBytes(new VideoDtos.UploadMetadata(team, null, "Unsafe", "U15", null)));
        var file = new MockMultipartFile("file", "fake.mp4", "video/mp4", "executable".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/v1/videos").file(metadata).file(file).with(coach(academy, team)))
                .andExpect(status().isUnsupportedMediaType());
        verify(storage, never()).put(any(), any(), anyLong(), any());
    }
    @Test void coachCannotListAnotherTeamAndParentCannotUpload() throws Exception {
        mvc.perform(get("/api/v1/videos").param("teamId", team.toString()).with(coach(academy, UUID.randomUUID())))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/videos").param("teamId", team.toString())
                .with(jwt().jwt(j -> j.claim("academy_id", academy.toString())).authorities(new SimpleGrantedAuthority("ROLE_PARENT"))))
                .andExpect(status().isForbidden());
    }
    @Test void tenantCannotReadAnotherAcademysVideoEvenWithSameTeamClaim() throws Exception {
        UUID id = upload();
        mvc.perform(get("/api/v1/videos/{id}", id).with(coach(UUID.randomUUID(), team)))
                .andExpect(status().isForbidden());
    }
    @Test void presignedUploadMustBeVerifiedBeforeAnalysisAndDownloadIsDisabled() throws Exception {
        when(storage.uploadUrl(any(), any())).thenReturn("https://storage.example/private-upload");
        var input = new VideoDtos.PresignedUpload(new VideoDtos.UploadMetadata(team, null, "Match", "U15", null), "video/mp4", 12);
        var result = mvc.perform(post("/api/v1/videos/uploads").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsBytes(input)).with(coach(academy, team)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.expiresInSeconds").value(900)).andReturn();
        UUID id = UUID.fromString(mapper.readTree(result.getResponse().getContentAsString()).path("videoId").asString(""));
        mvc.perform(post("/api/v1/videos/{id}/analysis", id).with(coach(academy, team))).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/videos/{id}/complete", id).with(coach(academy, team))).andExpect(status().isOk());
        verify(storage).verify(any(), eq(12L), eq("video/mp4"));
        mvc.perform(get("/api/v1/videos/{id}/download", id).with(coach(academy, team))).andExpect(status().isForbidden());
    }
    @Test void refusesOversizedUploadSessionsAndEmptyFiles() throws Exception {
        var input = new VideoDtos.PresignedUpload(new VideoDtos.UploadMetadata(team, null, "Match", "U15", null), "video/mp4", Long.MAX_VALUE);
        for (String path : java.util.List.of("uploads", "multipart-uploads"))
            mvc.perform(post("/api/v1/videos/" + path).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsBytes(input)).with(coach(academy, team))).andExpect(status().is(413));
        var metadata = new org.springframework.mock.web.MockMultipartFile("metadata", "", "application/json", mapper.writeValueAsBytes(input.metadata()));
        var empty = new org.springframework.mock.web.MockMultipartFile("file", "empty.mp4", "video/mp4", new byte[0]);
        mvc.perform(multipart("/api/v1/videos").file(metadata).file(empty).with(coach(academy, team))).andExpect(status().is(413));
        verify(storage, never()).put(any(), any(), anyLong(), any());
    }
    @Test void calibrationIsValidatedStoredAndSentToTheWorker() throws Exception {
        UUID id = upload();
        String corners = "{\"atSeconds\":0,\"area\":\"FULL\",\"lengthM\":100,\"widthM\":64,\"points\":[%s]}";
        String ordered = "{\"x\":0.1,\"y\":0.1},{\"x\":0.9,\"y\":0.1},{\"x\":0.95,\"y\":0.9},{\"x\":0.05,\"y\":0.9}";
        String crossed = "{\"x\":0.1,\"y\":0.1},{\"x\":0.95,\"y\":0.9},{\"x\":0.9,\"y\":0.1},{\"x\":0.05,\"y\":0.9}";
        var url = "/api/v1/videos/{id}/calibration";
        mvc.perform(put(url, id).with(coach(academy, team)).contentType(MediaType.APPLICATION_JSON).content(corners.formatted(crossed)))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url, id).with(coach(academy, UUID.randomUUID())).contentType(MediaType.APPLICATION_JSON).content(corners.formatted(ordered)))
                .andExpect(status().isForbidden());
        mvc.perform(put(url, id).with(coach(academy, team)).contentType(MediaType.APPLICATION_JSON).content(corners.formatted(ordered)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.calibration.lengthM").value(100));
        mvc.perform(get("/api/v1/videos/{id}", id).with(coach(academy, team)))
                .andExpect(jsonPath("$.calibration.points[2].x").value(0.95));
        var rabbit = mock(org.springframework.amqp.rabbit.core.RabbitTemplate.class);
        var sent = new java.util.concurrent.atomic.AtomicReference<byte[]>();
        doAnswer(call -> {
            sent.set(((org.springframework.amqp.core.Message) call.getArgument(2)).getBody());
            ((org.springframework.amqp.rabbit.connection.CorrelationData) call.getArgument(3)).getFuture()
                    .complete(new org.springframework.amqp.rabbit.connection.CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(any(String.class), any(String.class), any(org.springframework.amqp.core.Message.class),
                any(org.springframework.amqp.rabbit.connection.CorrelationData.class));
        TenantContext.runAs(academy, () -> {
            try {
                var job = jobs.findByVideoId(id, org.springframework.data.domain.PageRequest.of(0, 1)).getContent().getFirst();
                new AnalysisPublisher(rabbit, mapper).publish(job, videos.findById(id).orElseThrow());
            } catch (Exception ex) { throw new IllegalStateException(ex); }
        });
        assertThat(mapper.readTree(sent.get()).path("calibration").path("points").get(1).path("x").asDouble()).isEqualTo(0.9);
    }
    @Test void unauthenticatedRequestsAreRejected() throws Exception {
        mvc.perform(get("/api/v1/videos").param("teamId", team.toString())).andExpect(status().isUnauthorized());
    }
    @Test void multipartUploadCanResumeAndRejectsMissingPartsBeforeCompleting() throws Exception {
        when(storage.startMultipart(any(), any())).thenReturn("s3-upload-id");
        when(storage.partUploadUrl(any(), any(), anyInt())).thenReturn("https://storage.example/signed-part");
        var input = new VideoDtos.PresignedUpload(new VideoDtos.UploadMetadata(team, null, "Full match", "U15", null),
                "video/mp4", VideoService.PART_SIZE + 12);
        var result = mvc.perform(post("/api/v1/videos/multipart-uploads").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsBytes(input)).with(coach(academy, team)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.uploadId").value("s3-upload-id")).andReturn();
        UUID id = UUID.fromString(mapper.readTree(result.getResponse().getContentAsString()).path("videoId").asString(""));
        mvc.perform(get("/api/v1/videos/{id}/upload-session", id).with(coach(academy, team)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.partSizeBytes").value(VideoService.PART_SIZE));
        mvc.perform(get("/api/v1/videos/{id}/parts/2", id).with(coach(academy, team)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.expiresInSeconds").value(900));
        mvc.perform(get("/api/v1/videos/{id}/parts/3", id).with(coach(academy, team))).andExpect(status().isBadRequest());
        var one = new VideoDtos.PartETag(1, "0123456789abcdef0123456789abcdef");
        var two = new VideoDtos.PartETag(2, "fedcba9876543210fedcba9876543210");
        mvc.perform(post("/api/v1/videos/{id}/complete-multipart", id).with(coach(academy, team))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(new VideoDtos.CompleteMultipart(List.of(one)))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/videos/{id}/complete-multipart", id).with(coach(academy, team))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(new VideoDtos.CompleteMultipart(List.of(two, one)))))
                .andExpect(status().isOk());
        verify(storage).completeMultipart(any(), eq("s3-upload-id"), eq(List.of(one, two)));
        mvc.perform(get("/api/v1/videos/{id}/jobs", id).with(coach(academy, team)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }
    @Test void retentionSettingsAreTenantScopedIdempotentAndNewestWins() {
        UUID eventId = UUID.randomUUID(); Instant now = Instant.now();
        TenantContext.runAs(academy, () -> {
            assertThat(policy.days()).isEqualTo(365);
            policy.update(eventId, now, 30);
            policy.update(eventId, now.plusSeconds(1), 120);
            policy.update(UUID.randomUUID(), now.minusSeconds(60), 90);
            assertThat(policy.days()).isEqualTo(30);
        });
        TenantContext.runAs(UUID.randomUUID(), () -> assertThat(policy.days()).isEqualTo(365));
    }
    @Test void shorterAcademyRetentionDeletesExistingObjectsAndLeavesTombstoneMetadata() throws Exception {
        UUID id = upload();
        jdbc.update("update video_asset set created_at = ? where id = ? and academy_id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(40 * 86400L)), id, academy);
        TenantContext.runAs(academy, () -> policy.update(UUID.randomUUID(), Instant.now(), 30));
        TenantOperations tenants = mock(TenantOperations.class);
        doAnswer(call -> {
            java.util.function.Consumer<UUID> callback = call.getArgument(0);
            TenantContext.runAs(academy, () -> callback.accept(academy));
            return null;
        }).when(tenants).forEachTenant(any());
        new VideoRetention(videos, storage, tenants, transaction, events, policy).purge();
        verify(storage).delete(argThat(key -> key.endsWith(id.toString())));
        TenantContext.runAs(academy, () -> assertThat(videos.findById(id).orElseThrow().state).isEqualTo(VideoAsset.State.DELETED));
    }
    @Test void retentionContinuesWhenOneObjectCannotBeDeleted() throws Exception {
        UUID blocked = upload(), expired = upload();
        jdbc.update("update video_asset set created_at = ? where academy_id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(400 * 86400L)), academy);
        doThrow(new IllegalStateException("storage unavailable")).when(storage).delete(argThat(key -> key != null && key.endsWith(blocked.toString())));
        TenantOperations tenants = mock(TenantOperations.class);
        doAnswer(call -> {
            java.util.function.Consumer<UUID> callback = call.getArgument(0);
            TenantContext.runAs(academy, () -> callback.accept(academy));
            return null;
        }).when(tenants).forEachTenant(any());
        new VideoRetention(videos, storage, tenants, transaction, events, policy).purge();
        TenantContext.runAs(academy, () -> {
            assertThat(videos.findById(blocked).orElseThrow().state).isEqualTo(VideoAsset.State.READY);
            assertThat(videos.findById(expired).orElseThrow().state).isEqualTo(VideoAsset.State.DELETED);
        });
    }
    @Test void unansweredAnalysisTimesOutAndCanBeRequestedAgain() throws Exception {
        UUID stale = upload(), recent = upload();
        dispatched(stale, Duration.ofMinutes(121)); dispatched(recent, Duration.ofMinutes(119));
        new AnalysisTimeout(jobs, onlyThisAcademy(), transaction, Duration.ofHours(2)).expire();
        TenantContext.runAs(academy, () -> {
            assertThat(onlyJob(stale).status).isEqualTo(AnalysisJob.Status.FAILED);
            assertThat(onlyJob(stale).completedAt).isNotNull();
            assertThat(onlyJob(recent).status).isEqualTo(AnalysisJob.Status.DISPATCHED);
        });
        mvc.perform(post("/api/v1/videos/{id}/analysis", recent).with(coach(academy, team))).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/videos/{id}/analysis", stale).with(coach(academy, team))).andExpect(status().is2xxSuccessful());
    }
    @Test void lateResultStillCompletesATimedOutAnalysis() throws Exception {
        UUID video = upload();
        dispatched(video, Duration.ofHours(3));
        new AnalysisTimeout(jobs, onlyThisAcademy(), transaction, Duration.ofHours(2)).expire();
        var listener = new VideoResultListener(jobs, mapper, transaction);
        listener.receive(result(video, "analysis.failed"));
        TenantContext.runAs(academy, () -> assertThat(onlyJob(video).status).isEqualTo(AnalysisJob.Status.FAILED));
        listener.receive(result(video, "analysis.completed"));
        TenantContext.runAs(academy, () -> assertThat(onlyJob(video).status).isEqualTo(AnalysisJob.Status.SUCCEEDED));
    }
    @Test void failureReportedByTheWorkerIsFinal() throws Exception {
        UUID video = upload();
        dispatched(video, Duration.ofMinutes(1));
        var listener = new VideoResultListener(jobs, mapper, transaction);
        listener.receive(result(video, "analysis.failed"));
        listener.receive(result(video, "analysis.completed"));
        TenantContext.runAs(academy, () -> assertThat(onlyJob(video).status).isEqualTo(AnalysisJob.Status.FAILED));
    }
    private void dispatched(UUID video, Duration ago) {
        jdbc.update("update analysis_job set status = 'DISPATCHED', dispatched_at = ? where video_id = ?", java.sql.Timestamp.from(Instant.now().minus(ago)), video);
    }
    private AnalysisJob onlyJob(UUID video) { return jobs.findByVideoId(video, org.springframework.data.domain.Pageable.unpaged()).getContent().get(0); }
    private org.springframework.amqp.core.Message result(UUID video, String type) throws Exception {
        UUID job = TenantContext.withTenant(academy, () -> onlyJob(video).getId());
        return new org.springframework.amqp.core.Message(mapper.writeValueAsBytes(java.util.Map.of("schemaVersion", 1, "type", type,
                "academyId", academy, "jobId", job, "videoId", video, "teamId", team)));
    }
    private TenantOperations onlyThisAcademy() {
        TenantOperations tenants = mock(TenantOperations.class);
        doAnswer(call -> {
            java.util.function.Consumer<UUID> callback = call.getArgument(0);
            TenantContext.runAs(academy, () -> callback.accept(academy));
            return null;
        }).when(tenants).forEachTenant(any());
        return tenants;
    }
    private void settings(TenantOperations tenants, String json) {
        new RetentionSettingsListener(mapper, policy, tenants).receive(new org.springframework.amqp.core.Message(json.getBytes(StandardCharsets.UTF_8)));
    }
    @Test void academySettingsEventsChangeRetentionAndInvalidOnesAreRejected() {
        TenantOperations tenants = mock(TenantOperations.class);
        String event = "{\"eventId\":\"%s\",\"version\":1,\"type\":\"%s\",\"academyId\":\"%s\",\"occurredAt\":\"%s\",\"payload\":{\"rawVideoRetentionDays\":%s}}";
        settings(tenants, event.formatted(UUID.randomUUID(), "academy.settings.updated", academy, Instant.now(), "45"));
        verify(tenants).register(academy);
        TenantContext.runAs(academy, () -> assertThat(policy.days()).isEqualTo(45));
        for (String json : List.of("not json", event.formatted(UUID.randomUUID(), "season.updated", academy, Instant.now(), "10"),
                event.formatted(UUID.randomUUID(), "academy.settings.updated", academy, Instant.now(), "\"many\""),
                event.formatted(UUID.randomUUID(), "academy.settings.updated", academy, Instant.now(), "0")))
            assertThatThrownBy(() -> settings(tenants, json)).as(json).isInstanceOf(org.springframework.amqp.AmqpRejectAndDontRequeueException.class);
        TenantContext.runAs(academy, () -> assertThat(policy.days()).isEqualTo(45));
    }
    @Test void dispatcherSendsReadyVideosRetriesBrokerFailuresAndDropsExpiredOnes() throws Exception {
        UUID sent = upload(), failing = upload(), expired = upload();
        jdbc.update("update video_asset set created_at = ? where id = ?", java.sql.Timestamp.from(Instant.now().minusSeconds(400 * 86400L)), expired);
        AnalysisPublisher publisher = mock(AnalysisPublisher.class);
        doThrow(new IllegalStateException("broker down")).when(publisher).publish(any(), argThat(video -> video != null && video.getId().equals(failing)));
        var dispatcher = new AnalysisDispatcher(jobs, videos, publisher, transaction, onlyThisAcademy(), policy);
        dispatcher.dispatch(); dispatcher.dispatch();
        TenantContext.runAs(academy, () -> {
            assertThat(onlyJob(sent)).satisfies(job -> { assertThat(job.status).isEqualTo(AnalysisJob.Status.DISPATCHED); assertThat(job.dispatchedAt).isNotNull(); });
            assertThat(onlyJob(failing)).satisfies(job -> {
                assertThat(job.status).isEqualTo(AnalysisJob.Status.QUEUED); assertThat(job.attempts).isEqualTo(1);
                assertThat(job.nextAttemptAt).isAfter(Instant.now());
            });
            assertThat(onlyJob(expired).status).isEqualTo(AnalysisJob.Status.FAILED);
        });
        verify(publisher, times(2)).publish(any(), any());
    }
}
