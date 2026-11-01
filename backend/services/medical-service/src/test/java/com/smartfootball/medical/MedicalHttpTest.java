package com.smartfootball.medical;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MedicalController.class)
@Import(MedicalService.class)
class MedicalHttpTest {
    private static final UUID PLAYER = UUID.fromString("e739d3d9-5be2-4665-8880-e20ef3ad622a");
    private static final UUID TEAM = UUID.fromString("533c5233-37d2-49af-ac6b-2d3976ba8d44");
    @Autowired MockMvc http;
    @Autowired ObjectMapper json;
    @MockitoBean MedicalRepository repository;
    @MockitoBean PlayerDirectory directory;
    @MockitoBean JwtDecoder decoder;

    @Test
    void anonymousRequestsAreRejected() throws Exception {
        http.perform(get("/api/v1/medical-records").param("playerId", PLAYER.toString()).param("teamId", TEAM.toString()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(repository, directory);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "COACH"})
    void administratorAndCoachRolesDoNotGrantMedicalReadOrWrite(String role) throws Exception {
        http.perform(get("/api/v1/medical-records").with(actor(role, TEAM, PLAYER))
                        .param("playerId", PLAYER.toString()).param("teamId", TEAM.toString()))
                .andExpect(status().isForbidden());
        http.perform(post("/api/v1/medical-records").with(actor(role, TEAM, PLAYER))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request())))
                .andExpect(status().isForbidden());
        verifyNoInteractions(repository, directory);
    }

    @Test
    void unassignedMedicalStaffCannotReadOrWriteAnotherTeam() throws Exception {
        http.perform(get("/api/v1/medical-records").with(actor("MEDICAL_STAFF", UUID.randomUUID(), null))
                        .param("playerId", PLAYER.toString()).param("teamId", TEAM.toString()))
                .andExpect(status().isForbidden());
        http.perform(post("/api/v1/medical-records").with(actor("MEDICAL_STAFF", null, null))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request())))
                .andExpect(status().isForbidden());
        verifyNoInteractions(repository, directory);
    }

    @Test
    void assignedMedicalStaffCanCreateAValidatedRecord() throws Exception {
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        http.perform(post("/api/v1/medical-records").with(actor("MEDICAL_STAFF", TEAM, null))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request())))
                .andExpect(status().isCreated()).andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.playerId").value(PLAYER.toString()))
                .andExpect(jsonPath("$.summary").value("Follow-up recorded"));
        verify(directory).requirePlayer(eq(PLAYER), eq(TEAM), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PLAYER", "PARENT"})
    void familiesMayReadOnlyTheirOwnPlayerRecords(String role) throws Exception {
        MedicalRecord record = new MedicalRecord(request());
        when(repository.findByPlayerIdAndTeamId(eq(PLAYER), eq(TEAM), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(record), PageRequest.of(0, 20), 1));
        when(repository.findById(record.id)).thenReturn(Optional.of(record));
        http.perform(get("/api/v1/medical-records").with(actor(role, null, PLAYER))
                        .param("playerId", PLAYER.toString()).param("teamId", TEAM.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(record.id.toString()));
        http.perform(get("/api/v1/medical-records/" + record.id).with(actor(role, null, PLAYER)))
                .andExpect(status().isOk());
        http.perform(get("/api/v1/medical-records/" + record.id).with(actor(role, TEAM, UUID.randomUUID())))
                .andExpect(status().isForbidden());
    }

    @Test
    void wrongChildListIsDeniedBeforeQuery() throws Exception {
        http.perform(get("/api/v1/medical-records").with(actor("PARENT", TEAM, UUID.randomUUID()))
                        .param("playerId", PLAYER.toString()).param("teamId", TEAM.toString()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(repository);
    }

    @Test
    void summaryAndRecordedDateAreValidatedBeforeWrite() throws Exception {
        http.perform(post("/api/v1/medical-records").with(actor("MEDICAL_STAFF", TEAM, null))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(new CreateMedicalRecord(PLAYER, TEAM, LocalDate.now().plusDays(1), " "))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.summary").exists())
                .andExpect(jsonPath("$.errors.recordedOn").exists());
        verifyNoInteractions(repository, directory);
    }

    @Test
    void excessivePageOffsetIsAClientError() throws Exception {
        http.perform(get("/api/v1/medical-records").with(actor("MEDICAL_STAFF", TEAM, null))
                        .param("playerId", PLAYER.toString()).param("teamId", TEAM.toString())
                        .param("page", "2147483647").param("size", "100"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    private CreateMedicalRecord request() {
        return new CreateMedicalRecord(PLAYER, TEAM, LocalDate.of(2026, 10, 30), "Follow-up recorded");
    }

    private JwtRequestPostProcessor actor(String role, UUID team, UUID player) {
        return jwt().jwt(token -> token.subject("actor").claim("realm_access", Map.of("roles", List.of(role)))
                .claim("team_ids", team == null ? List.of() : List.of(team.toString()))
                .claim("player_ids", player == null ? List.of() : List.of(player.toString())));
    }
}
