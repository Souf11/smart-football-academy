package com.smartfootball.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class AcademyApiIntegrationTest {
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
    @Autowired AcademyRepository academies;
    @Autowired TeamRepository teams;
    @MockitoBean JwtDecoder decoder;

    @BeforeEach
    void clear() {
        teams.deleteAll();
        academies.deleteAll();
    }

    @Test
    void adminCrudPersistsAndProtectsAcademyForeignKey() throws Exception {
        String academyId = createAcademy();
        String teamJson = mapper.writeValueAsString(new TeamRequest(UUID.fromString(academyId), "U15 A", TeamCategory.U15, "2026-2027"));
        JsonNode team = mapper.readTree(mvc.perform(post("/api/v1/teams").with(actor("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content(teamJson))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String teamId = team.get("id").asText();
        mvc.perform(delete("/api/v1/academies/" + academyId).with(actor("ADMIN"))).andExpect(status().isConflict());
        mvc.perform(put("/api/v1/teams/" + teamId).with(actor("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(teamJson.replace("U15 A", "U15 B")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("U15 B"));
        assertThat(teams.findById(UUID.fromString(teamId)).orElseThrow().name).isEqualTo("U15 B");
        mvc.perform(get("/api/v1/teams").with(actor("ADMIN"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(delete("/api/v1/teams/" + teamId).with(actor("ADMIN"))).andExpect(status().isNoContent());
        assertThat(teams.findById(UUID.fromString(teamId)).orElseThrow().archived).isTrue();
        mvc.perform(get("/api/v1/teams/" + teamId).with(actor("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true));
        mvc.perform(get("/api/v1/teams").with(actor("ADMIN"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/teams?includeArchived=true").with(actor("ADMIN"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(put("/api/v1/teams/" + teamId).with(actor("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(teamJson)).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/academies/" + academyId).with(actor("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/academies/" + academyId).with(actor("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true));
        mvc.perform(get("/api/v1/academies").with(actor("ADMIN"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post("/api/v1/teams").with(actor("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(teamJson)).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/teams/" + teamId + "/restore").with(actor("ADMIN"))).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/academies/" + academyId + "/restore").with(actor("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(false));
        mvc.perform(post("/api/v1/teams/" + teamId + "/restore").with(actor("COACH", UUID.fromString(teamId))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/teams/" + teamId + "/restore").with(actor("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(false));
        mvc.perform(put("/api/v1/teams/" + teamId).with(actor("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(teamJson)).andExpect(status().isOk());
        assertThat(teams.count()).isEqualTo(1);
        String emptyAcademyId = createAcademy();
        mvc.perform(delete("/api/v1/academies/" + emptyAcademyId).with(actor("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/academies/" + emptyAcademyId).with(actor("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true));
        assertThat(academies.findById(UUID.fromString(emptyAcademyId)).orElseThrow().archived).isTrue();
    }

    @Test
    void authenticationValidationAndTeamOwnershipAreEnforced() throws Exception {
        mvc.perform(get("/api/v1/teams")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/academies").with(actor("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\",\"city\":\"Casablanca\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        String academyId = createAcademy();
        Team own = teams.save(new Team(new TeamRequest(UUID.fromString(academyId), "Own", TeamCategory.U15, "2026-2027")));
        Team other = teams.save(new Team(new TeamRequest(UUID.fromString(academyId), "Other", TeamCategory.U15, "2026-2027")));
        mvc.perform(get("/api/v1/teams/" + other.id).with(actor("COACH", own.id))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/teams").with(actor("COACH", own.id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(own.id.toString()));
        mvc.perform(get("/api/v1/teams?size=101").with(actor("ADMIN"))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/teams?page=2147483647&size=100").with(actor("ADMIN"))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/teams").with(actor("PARENT"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/teams/" + own.id).with(actor("MEDICAL_STAFF", own.id))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/academies").with(actor("MEDICAL_STAFF", own.id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/teams/" + other.id).with(actor("MEDICAL_STAFF", own.id))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/teams/" + own.id).with(actor("MEDICAL_STAFF", own.id))).andExpect(status().isForbidden());
    }

    @Test
    void analystCanDiscoverOnlyAssignedTeamsAndAcademyIncludingScopedHistory() throws Exception {
        String academyId = createAcademy();
        Team own = teams.save(new Team(new TeamRequest(UUID.fromString(academyId), "Own", TeamCategory.U15, "2026-2027")));
        Team other = teams.save(new Team(new TeamRequest(UUID.fromString(academyId), "Other", TeamCategory.U15, "2026-2027")));
        mvc.perform(get("/api/v1/teams/" + own.id).with(actor("ANALYST", own.id))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/academies/" + academyId).with(actor("ANALYST", own.id))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/teams/" + other.id).with(actor("ANALYST", own.id))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/teams/" + own.id).with(actor("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/teams?includeArchived=true").with(actor("ANALYST", own.id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(own.id.toString()));
        mvc.perform(get("/api/v1/teams").with(actor("ANALYST", own.id)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post("/api/v1/teams/" + own.id + "/restore").with(actor("ANALYST", own.id)))
                .andExpect(status().isForbidden());
    }

    private String createAcademy() throws Exception {
        String result = mvc.perform(post("/api/v1/academies").with(actor("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Academy\",\"city\":\"Casablanca\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(result).get("id").asText();
    }

    private RequestPostProcessor actor(String role, UUID... ids) {
        return jwt().jwt(token -> token.subject("test-user").claim("realm_access", Map.of("roles", List.of(role)))
                .claim("team_ids", java.util.Arrays.stream(ids).map(UUID::toString).toList()));
    }
}
