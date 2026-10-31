package com.smartfootball.training;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({TrainingSessionController.class, MatchController.class})
class ScheduleHttpTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockitoBean ScheduleService service;
    @MockitoBean JwtDecoder decoder;

    @Test
    void schedulesRequireAuthentication() throws Exception {
        mvc.perform(get("/api/v1/training-sessions"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(service);
    }

    @Test
    void invalidInputStopsBeforeBusinessOperations() throws Exception {
        String invalid = """
                {"teamId":null,"title":" ","startsAt":"2026-11-02T14:00:00Z",
                 "durationMinutes":0,"location":"Pitch"}
                """;
        mvc.perform(post("/api/v1/training-sessions").with(jwt())
                        .contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.teamId").exists())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.durationMinutes").exists());
        verifyNoInteractions(service);
    }

    @Test
    void creatingMatchReturnsItsLocationAndRepresentation() throws Exception {
        UUID id = UUID.randomUUID();
        UUID team = UUID.randomUUID();
        var request = new ScheduleRequest(team, "Friendly", Instant.parse("2026-11-02T14:00:00Z"),
                90, "Pitch", "City Academy");
        var response = new ScheduleResponse(id, team, request.title(), request.startsAt(),
                request.durationMinutes(), request.location(), request.opponent());
        when(service.create(eq(ActivityType.MATCH), eq(request), any())).thenReturn(response);

        mvc.perform(post("/api/v1/matches").with(jwt())
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/matches/" + id))
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.opponent").value("City Academy"));
    }
}
