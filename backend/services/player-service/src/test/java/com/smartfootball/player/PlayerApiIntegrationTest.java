package com.smartfootball.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doNothing;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class PlayerApiIntegrationTest {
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
    @Autowired PlayerRepository players;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean TeamClient teams;

    @BeforeEach
    void clear() { players.deleteAll(); }

    @Test
    void coachCrudPersistsProfilesAndVerifiesTeamReference() throws Exception {
        UUID teamId = UUID.randomUUID();
        PlayerRequest request = PlayerServiceTest.request(teamId);
        String created = mvc.perform(post("/api/v1/players").with(actor("COACH", teamId, null))
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(created).get("id").asText();
        verify(teams).requireActiveTeam(teamId, "token");
        PlayerRequest updated = new PlayerRequest(teamId, "Amine", request.lastName(), request.dateOfBirth(), Position.FORWARD, DominantFoot.BOTH);
        mvc.perform(put("/api/v1/players/" + id).with(actor("COACH", teamId, null))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(updated)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Amine"));
        assertThat(players.findById(UUID.fromString(id)).orElseThrow().position).isEqualTo(Position.FORWARD);
        verify(teams).requireExistingTeam(teamId, "token");
        mvc.perform(get("/api/v1/players?teamId=" + teamId).with(actor("COACH", teamId, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(delete("/api/v1/players/" + id).with(actor("COACH", teamId, null))).andExpect(status().isNoContent());
        assertThat(players.count()).isEqualTo(1);
        assertThat(players.findById(UUID.fromString(id)).orElseThrow().archived).isTrue();
        mvc.perform(get("/api/v1/players/" + id).with(actor("ADMIN", null, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true));
        mvc.perform(get("/api/v1/players?teamId=" + teamId).with(actor("COACH", teamId, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/players?teamId=" + teamId + "&includeArchived=true").with(actor("COACH", teamId, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(put("/api/v1/players/" + id).with(actor("COACH", teamId, null))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(updated))).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/players/" + id + "/restore").with(actor("PARENT", null, UUID.fromString(id))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/players/" + id + "/restore").with(actor("COACH", teamId, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(false));
    }

    @Test
    void profileAndRosterAccessUseTrustedJwtAssignments() throws Exception {
        Player own = players.save(new Player(PlayerServiceTest.request(UUID.randomUUID())));
        Player other = players.save(new Player(PlayerServiceTest.request(UUID.randomUUID())));
        mvc.perform(get("/api/v1/players/" + own.id)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/players/" + own.id).with(actor("PARENT", null, own.id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(own.id.toString()));
        mvc.perform(get("/api/v1/players/" + other.id).with(actor("PARENT", null, own.id))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/players?teamId=" + own.teamId).with(actor("PARENT", null, own.id))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/players?teamId=" + other.teamId).with(actor("COACH", own.teamId, null))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/players").with(actor("COACH", own.teamId, null))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/players?size=101").with(actor("ADMIN", null, null))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/players?page=2147483647&size=100").with(actor("ADMIN", null, null))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/players/" + own.id).with(actor("MEDICAL_STAFF", own.teamId, null))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/players?teamId=" + own.teamId).with(actor("MEDICAL_STAFF", own.teamId, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/players/" + other.id).with(actor("MEDICAL_STAFF", own.teamId, null))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/players/" + own.id).with(actor("MEDICAL_STAFF", own.teamId, null))).andExpect(status().isForbidden());
    }

    @Test
    void invalidProfileAndTeamTransferAreRejected() throws Exception {
        UUID teamId = UUID.randomUUID();
        PlayerRequest invalid = new PlayerRequest(teamId, "", "Amrani", LocalDate.now().plusDays(1), Position.DEFENDER, DominantFoot.RIGHT);
        mvc.perform(post("/api/v1/players").with(actor("ADMIN", null, null))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        Player player = players.save(new Player(PlayerServiceTest.request(teamId)));
        mvc.perform(put("/api/v1/players/" + player.id).with(actor("ADMIN", null, null))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(PlayerServiceTest.request(UUID.randomUUID()))))
                .andExpect(status().isConflict());
        assertThat(players.findById(player.id).orElseThrow().teamId).isEqualTo(teamId);
    }

    @Test
    void archivedTeamBlocksNewPlayersWhileExistingProfileRemainsEditable() throws Exception {
        UUID archivedTeam = UUID.randomUUID();
        PlayerRequest request = PlayerServiceTest.request(archivedTeam);
        Player existing = players.save(new Player(request));
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Team is archived"))
                .when(teams).requireActiveTeam(archivedTeam, "token");
        mvc.perform(post("/api/v1/players").with(actor("COACH", archivedTeam, null))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
        PlayerRequest edited = new PlayerRequest(archivedTeam, "Updated", request.lastName(), request.dateOfBirth(),
                request.position(), request.dominantFoot());
        mvc.perform(put("/api/v1/players/" + existing.id).with(actor("COACH", archivedTeam, null))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(edited)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.firstName").value("Updated"));
        verify(teams).requireExistingTeam(archivedTeam, "token");
        assertThat(players.count()).isEqualTo(1);
        assertThat(players.findById(existing.id).orElseThrow().firstName).isEqualTo("Updated");
        mvc.perform(delete("/api/v1/players/" + existing.id).with(actor("COACH", archivedTeam, null))).andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/players/" + existing.id + "/restore").with(actor("COACH", archivedTeam, null)))
                .andExpect(status().isConflict());
        assertThat(players.findById(existing.id).orElseThrow().archived).isTrue();
        doNothing().when(teams).requireActiveTeam(archivedTeam, "token");
        mvc.perform(post("/api/v1/players/" + existing.id + "/restore").with(actor("COACH", archivedTeam, null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(false));
        mvc.perform(post("/api/v1/players").with(actor("COACH", archivedTeam, null))
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
        assertThat(players.count()).isEqualTo(2);
    }

    private RequestPostProcessor actor(String role, UUID teamId, UUID playerId) {
        return jwt().jwt(token -> token.subject("test-user").claim("realm_access", Map.of("roles", List.of(role)))
                .claim("team_ids", teamId == null ? List.of() : List.of(teamId.toString()))
                .claim("player_ids", playerId == null ? List.of() : List.of(playerId.toString())));
    }
}
