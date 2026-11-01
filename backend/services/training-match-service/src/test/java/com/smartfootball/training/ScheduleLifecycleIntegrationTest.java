package com.smartfootball.training;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class ScheduleLifecycleIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ScheduleRepository schedules;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean TeamDirectory teams;

    @BeforeEach
    void clear() { schedules.deleteAll(); }

    @Test
    void archivedTeamCannotReceiveNewActivitiesButExistingHistoryCanBeUpdated() throws Exception {
        UUID teamId = UUID.randomUUID();
        var token = jwt().jwt(value -> value.subject("coach").claim("realm_access", Map.of("roles", List.of("COACH")))
                .claim("team_ids", List.of(teamId.toString())));
        var request = new ScheduleRequest(teamId, "Historical training", Instant.parse("2026-11-02T14:00:00Z"),
                90, "Main pitch", null);
        var existing = schedules.saveAndFlush(new ScheduledActivity(ActivityType.TRAINING, request));
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Team is archived"))
                .when(teams).requireActiveExists(eq(teamId), any());
        mvc.perform(post("/api/v1/training-sessions").with(token).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(request))).andExpect(status().isConflict());
        verify(teams).requireActiveExists(eq(teamId), any());
        var edited = new ScheduleRequest(teamId, "Edited historical training", request.startsAt(), 60, request.location(), null);
        mvc.perform(put("/api/v1/training-sessions/" + existing.id()).with(token).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(edited))).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Edited historical training"));
        assertThat(schedules.count()).isEqualTo(1);
        assertThat(schedules.findById(existing.id()).orElseThrow().title()).isEqualTo("Edited historical training");
        mvc.perform(get("/api/v1/training-sessions?page=2147483647&size=100").with(token))
                .andExpect(status().isBadRequest());
    }
}
