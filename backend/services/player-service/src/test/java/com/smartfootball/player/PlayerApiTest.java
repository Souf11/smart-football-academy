package com.smartfootball.player;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.smartfootball.common.messaging.DomainEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import java.time.Instant;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = PlayerApplication.class) @AutoConfigureMockMvc @ActiveProfiles("test")
class PlayerApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired EnrollmentEvents enrollment;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean PlayerTeamClient teamDirectory;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    UUID academy;
    UUID team;
    @BeforeEach void tenant() { academy = UUID.randomUUID(); team = UUID.randomUUID(); }
    RequestPostProcessor as(String role) { return as(role, List.of(), List.of()); }
    RequestPostProcessor as(String role, List<UUID> teams, List<UUID> players) {
        return jwt().jwt(j -> j.subject("test-" + role).claim("academy_id", academy.toString()).claim("team_ids", teams.stream().map(UUID::toString).toList())
                .claim("player_ids", players.stream().map(UUID::toString).toList()).claim("email", "parent@example.test").claim("email_verified", true))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
    String playerBody() {
        return "{\"firstName\":\"Youssef\",\"lastName\":\"Amrani\",\"birthDate\":\"2012-01-01\",\"teamId\":\"" + team + "\",\"category\":\"U15\",\"jerseyNumber\":10,\"position\":\"Milieu\",\"foot\":\"Droitier\"}";
    }
    JsonNode create() throws Exception {
        return mapper.readTree(mvc.perform(post("/api/v1/players").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(playerBody())).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }
    void guardian(UUID player) throws Exception {
        mvc.perform(post("/api/v1/players/" + player + "/guardians").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"subject\":\"test-PARENT\",\"name\":\"Parent Test\",\"relationship\":\"PARENT\",\"email\":\"parent@example.test\",\"phone\":\"+212612345678\"}"))
                .andExpect(status().isCreated());
    }
    void consent(UUID player, String purpose, boolean granted) throws Exception {
        mvc.perform(post("/api/v1/players/" + player + "/consents").with(as("PARENT", List.of(), List.of(player))).contentType(MediaType.APPLICATION_JSON)
                .content("{\"purpose\":\"" + purpose + "\",\"granted\":" + granted + ",\"policyVersion\":\"2026.1\"}"))
                .andExpect(status().isCreated());
    }
    @Test void restrictsCoachReadsToAssignedTeamsAndHidesDocuments() throws Exception {
        UUID player = UUID.fromString(create().path("id").asString(""));
        mvc.perform(get("/api/v1/players/" + player).with(as("COACH"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/players/" + player).with(as("COACH", List.of(team), List.of()))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/players").with(as("COACH", List.of(team), List.of()))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/players").param("teamId", team.toString()).with(as("COACH", List.of(team), List.of()))).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/players/" + player + "/documents").with(as("COACH", List.of(team), List.of()))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/players/teams/" + team + "/roster-ids").with(as("COACH", List.of(team), List.of()))).andExpect(status().isOk()).andExpect(jsonPath("$[0]").value(player.toString()));
    }
    @Test void enforcesParentsAndRevocableConsentBeforeVideoProcessing() throws Exception {
        UUID player = UUID.fromString(create().path("id").asString("")); guardian(player);
        mvc.perform(get("/api/v1/players/teams/" + team + "/video-consent").with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        consent(player, "VIDEO_CAPTURE", true); consent(player, "AI_ANALYSIS", true);
        mvc.perform(get("/api/v1/players/teams/" + team + "/video-consent").with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        consent(player, "AI_ANALYSIS", false);
        mvc.perform(get("/api/v1/players/teams/" + team + "/video-consent").with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
        mvc.perform(post("/api/v1/players/" + player + "/consents").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content("{\"purpose\":\"ACCOUNT\",\"granted\":true,\"policyVersion\":\"1\"}")).andExpect(status().isForbidden());
    }
    @Test void activatesOnlyAfterApprovalPaymentAndParentalConsentAndDeduplicatesEvents() throws Exception {
        UUID player = UUID.fromString(create().path("id").asString("")); guardian(player);
        mvc.perform(post("/api/v1/players/" + player + "/approve").with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.enrollmentStatus").value("PENDING"));
        DomainEvent event = new DomainEvent(UUID.randomUUID(), 1, "payment.received", academy, Instant.now(), mapper.valueToTree(Map.of("playerId", player)));
        enrollment.receive(event); enrollment.receive(event);
        mvc.perform(get("/api/v1/players/" + player).with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.enrollmentStatus").value("SUSPENDED"));
        consent(player, "ACCOUNT", true);
        mvc.perform(get("/api/v1/players/" + player).with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.enrollmentStatus").value("ACTIVE"));
        consent(player, "ACCOUNT", false);
        mvc.perform(get("/api/v1/players/" + player).with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.enrollmentStatus").value("SUSPENDED"));
    }
    @Test void acceptsParentPreregistrationAndBindsOnlyTheVerifiedGuardian() throws Exception {
        JsonNode preregistration = mapper.readTree(mvc.perform(post("/api/v1/player-preregistrations").with(as("PARENT")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"player\":" + playerBody() + ",\"guardianName\":\"Parent\",\"relationship\":\"PARENT\",\"phone\":\"+212612345678\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.teamId").isEmpty()).andReturn().getResponse().getContentAsString());
        mvc.perform(get("/api/v1/players/" + preregistration.path("id").asString("")).with(as("PARENT"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/players/" + preregistration.path("id").asString("")).with(as("PLAYER"))).andExpect(status().isForbidden());
        UUID unrelated = UUID.fromString(create().path("id").asString(""));
        mvc.perform(get("/api/v1/players/mine").with(as("PARENT"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(preregistration.path("id").asString("")));
        mvc.perform(get("/api/v1/players/mine").with(as("PLAYER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        var claimedPlayer = jwt().jwt(j -> j.subject("test-PLAYER").claim("academy_id", academy.toString())
                        .claim("player_id", unrelated.toString().toUpperCase(Locale.ROOT)).claim("player_ids", List.of("old-player-id")))
                .authorities(new SimpleGrantedAuthority("ROLE_PLAYER"));
        mvc.perform(get("/api/v1/players/mine").with(claimedPlayer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].id").value(unrelated.toString()));
        mvc.perform(get("/api/v1/players/" + unrelated).with(claimedPlayer)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/players").with(as("PARENT"))).andExpect(status().isForbidden());
        academy = UUID.randomUUID();
        mvc.perform(get("/api/v1/players/mine").with(as("PARENT", List.of(), List.of(unrelated)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }
    @Test void recordsProgressionAndValidatesEvaluationAgainstConfiguredRubric() throws Exception {
        UUID player = UUID.fromString(create().path("id").asString(""));
        mvc.perform(post("/api/v1/players/" + player + "/measurements").with(as("COACH", List.of(team), List.of())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"measuredOn\":\"2026-01-01\",\"heightCm\":165.50,\"weightKg\":55.20,\"sprint30mSeconds\":4.80}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.heightCm").value(165.5));
        String criterion = mapper.readTree(mvc.perform(post("/api/v1/evaluation-criteria").with(as("TECHNICAL_DIRECTOR")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Passing\",\"domain\":\"TECHNICAL\",\"maximumScore\":5,\"active\":true}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("id").asString("");
        String body = "{\"criterionId\":\"" + criterion + "\",\"evaluatedOn\":\"2026-01-01\",\"score\":%s}";
        mvc.perform(post("/api/v1/players/" + player + "/evaluations").with(as("COACH", List.of(team), List.of())).contentType(MediaType.APPLICATION_JSON).content(body.formatted(6))).andExpect(status().isBadRequest());
        String evaluation = mapper.readTree(mvc.perform(post("/api/v1/players/" + player + "/evaluations").with(as("COACH", List.of(team), List.of())).contentType(MediaType.APPLICATION_JSON).content(body.formatted(4)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("id").asString("");
        mvc.perform(post("/api/v1/players/" + player + "/evaluations/" + evaluation + "/validate").with(as("TECHNICAL_DIRECTOR"))).andExpect(status().isOk()).andExpect(jsonPath("$.validatedBy").value("test-TECHNICAL_DIRECTOR"));
        mvc.perform(get("/api/v1/players/" + player + "/measurements").with(as("PLAYER", List.of(), List.of(player)))).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }
    @Test void detectsStaleWritesAndPreventsCrossTenantIdentifierAccess() throws Exception {
        JsonNode player = create(); String url = "/api/v1/players/" + player.path("id").asString("");
        String update = playerBody().replace("\"firstName\":\"Youssef\"", "\"firstName\":\"Ali\"").replace("}", ",\"version\":0}");
        mvc.perform(put(url).with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(update)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(put(url).with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(update)).andExpect(status().isConflict());
        academy = UUID.randomUUID();
        mvc.perform(get(url).with(as("ADMIN"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/players").with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }
    @Test void keepsTheErrorBodyContractAndRejectsUnknownSortFields() throws Exception {
        String missing = "/api/v1/players/" + UUID.randomUUID();
        mvc.perform(get(missing).with(as("ADMIN"))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("about:blank")).andExpect(jsonPath("$.instance").value(missing))
                .andExpect(jsonPath("$.status").value(404)).andExpect(jsonPath("$.detail").isNotEmpty());
        mvc.perform(get("/api/v1/players?sort=nope,asc").with(as("ADMIN"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.instance").value("/api/v1/players"));
    }
    @Test void supportsSecondaryTeamsAndRevokesCoachAccessWhenMembershipIsRemoved() throws Exception {
        UUID player = UUID.fromString(create().path("id").asString("")); UUID secondary = UUID.randomUUID();
        String membership = "/api/v1/players/" + player + "/teams/" + secondary;
        mvc.perform(put(membership).with(as("COACH", List.of(secondary), List.of()))).andExpect(status().isForbidden());
        mvc.perform(put(membership).with(as("TECHNICAL_DIRECTOR"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.teamId").value(secondary.toString())).andExpect(jsonPath("$.primary").value(false));
        mvc.perform(put(membership).with(as("ADMIN"))).andExpect(status().isOk());
        org.mockito.Mockito.verify(teamDirectory, org.mockito.Mockito.times(2)).requireTeam(secondary);
        mvc.perform(get("/api/v1/players/" + player).with(as("COACH", List.of(secondary), List.of())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.teamId").value(team.toString()))
                .andExpect(jsonPath("$.teamIds", org.hamcrest.Matchers.containsInAnyOrder(team.toString(), secondary.toString())));
        mvc.perform(get("/api/v1/players").param("teamId", secondary.toString()).with(as("COACH", List.of(secondary), List.of())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/players/teams/" + secondary + "/roster-ids").with(as("COACH", List.of(secondary), List.of())))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0]").value(player.toString()));
        mvc.perform(get("/api/v1/players/teams/" + secondary + "/video-consent").with(as("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.playerCount").value(1)).andExpect(jsonPath("$.allowed").value(false));
        guardian(player); consent(player, "VIDEO_CAPTURE", true); consent(player, "AI_ANALYSIS", true);
        mvc.perform(get("/api/v1/players/teams/" + secondary + "/video-consent").with(as("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        mvc.perform(post("/api/v1/players/" + player + "/measurements").with(as("COACH", List.of(secondary), List.of()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"measuredOn\":\"2026-01-01\",\"heightCm\":165}"))
                .andExpect(status().isCreated());
        String assignmentPayload = jdbc.queryForObject("select payload from domain_outbox where academy_id = ? and event_type = 'team.assigned' and payload like ?",
                String.class, academy, "%" + secondary + "%");
        JsonNode assignment = mapper.readTree(assignmentPayload);
        assertThat(assignment.path("playerId").asString("")).isEqualTo(player.toString());
        assertThat(assignment.path("teamId").asString("")).isEqualTo(secondary.toString());
        assertThat(assignment.path("parentSubjectIds").isArray()).isTrue();
        mvc.perform(delete(membership).with(as("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/players/" + player).with(as("COACH", List.of(secondary), List.of()))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/players/" + player + "/measurements").with(as("COACH", List.of(secondary), List.of()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"measuredOn\":\"2026-01-01\",\"heightCm\":165}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/players").param("teamId", secondary.toString()).with(as("COACH", List.of(secondary), List.of())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/players/teams/" + secondary + "/roster-ids").with(as("COACH", List.of(secondary), List.of())))
                .andExpect(status().isOk()).andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(0)));
        mvc.perform(get("/api/v1/players/" + player).with(as("COACH", List.of(team), List.of()))).andExpect(status().isOk());
    }
    @Test void rejectsUnverifiedTeamsAndIsolatesAdditionalMembershipsByAcademy() throws Exception {
        UUID player = UUID.fromString(create().path("id").asString("")); UUID unknown = UUID.randomUUID();
        org.mockito.Mockito.doThrow(new com.smartfootball.common.api.NotFoundException("Team not found in this academy")).when(teamDirectory).requireTeam(unknown);
        mvc.perform(put("/api/v1/players/" + player + "/teams/" + unknown).with(as("ADMIN"))).andExpect(status().isNotFound());
        UUID secondary = UUID.randomUUID();
        mvc.perform(put("/api/v1/players/" + player + "/teams/" + secondary).with(as("ADMIN"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/players/" + player + "/teams").with(as("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(2)));
        mvc.perform(delete("/api/v1/players/" + player + "/teams/" + team).with(as("ADMIN"))).andExpect(status().isConflict());
        academy = UUID.randomUUID();
        mvc.perform(get("/api/v1/players/teams/" + secondary + "/roster-ids").with(as("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(0)));
        mvc.perform(put("/api/v1/players/" + player + "/teams/" + secondary).with(as("ADMIN"))).andExpect(status().isNotFound());
    }
}
