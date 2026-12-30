package com.smartfootball.academy;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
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
import java.util.UUID;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = AcademyApplication.class) @AutoConfigureMockMvc @ActiveProfiles("test")
class AcademyApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockitoBean JwtDecoder decoder;
    UUID academy;
    @BeforeEach void tenant() { academy = UUID.randomUUID(); }
    RequestPostProcessor as(String role) { return jwt().jwt(j -> j.subject("test-" + role).claim("academy_id", academy.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role)); }
    JsonNode postJson(String url, String body) throws Exception {
        return mapper.readTree(mvc.perform(post(url).with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }
    JsonNode branch() throws Exception { return postJson("/api/v1/branches", "{\"name\":\"Centre\",\"city\":\"Rabat\",\"address\":\"Terrain A\"}"); }

    @Test void createsReadsUpdatesAndDeletesBranchesWithVersionChecks() throws Exception {
        JsonNode branch = branch(); String url = "/api/v1/branches/" + branch.path("id").asString("");
        mvc.perform(get(url).with(as("TECHNICAL_DIRECTOR"))).andExpect(status().isOk()).andExpect(jsonPath("$.city").value("Rabat"));
        String update = "{\"name\":\"Centre\",\"city\":\"Sale\",\"address\":\"Terrain B\",\"version\":0}";
        mvc.perform(put(url).with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(update)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(put(url).with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(update)).andExpect(status().isConflict());
        mvc.perform(delete(url).with(as("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(get(url).with(as("ADMIN"))).andExpect(status().isNotFound());
    }
    @Test void enforcesReferencesBeforeRemovingABranch() throws Exception {
        String id = branch().path("id").asString("");
        JsonNode facility = postJson("/api/v1/facilities", "{\"branchId\":\"" + id + "\",\"name\":\"Terrain\",\"type\":\"PITCH\",\"capacity\":22,\"available\":true}");
        mvc.perform(get("/api/v1/facilities").with(as("COACH")).param("branchId", id)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(delete("/api/v1/branches/" + id).with(as("ADMIN"))).andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/facilities/" + facility.path("id").asString("")).with(as("ADMIN"))).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/branches/" + id).with(as("ADMIN"))).andExpect(status().isNoContent());
    }
    @Test void validatesTeamCoachBranchAndSeason() throws Exception {
        String first = branch().path("id").asString("");
        String second = postJson("/api/v1/branches", "{\"name\":\"Second\",\"city\":\"Fes\",\"address\":\"Rue A\"}").path("id").asString("");
        String coach = postJson("/api/v1/coaches", "{\"branchId\":\"" + first + "\",\"subject\":\"coach-subject\",\"firstName\":\"Ali\",\"lastName\":\"Coach\",\"email\":\"coach@example.test\"}").path("id").asString("");
        String team = "{\"branchId\":\"%s\",\"coachId\":\"%s\",\"name\":\"Cadets\",\"category\":\"U15\",\"season\":\"2026-2027\"}";
        mvc.perform(post("/api/v1/teams").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(team.formatted(second, coach))).andExpect(status().isConflict());
        JsonNode result = postJson("/api/v1/teams", team.formatted(first, coach));
        mvc.perform(delete("/api/v1/coaches/" + coach).with(as("ADMIN"))).andExpect(status().isConflict());
        mvc.perform(get("/api/v1/teams/" + result.path("id").asString("")).with(jwt().jwt(j -> j.subject("coach").claim("academy_id", academy.toString()).claim("team_ids", java.util.List.of(result.path("id").asString("")))).authorities(new SimpleGrantedAuthority("ROLE_COACH")))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/teams").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content(team.formatted(first, coach).replace("2026-2027", "2026-2028"))).andExpect(status().isBadRequest());
    }
    @Test void blocksAnonymousWritesAndPlayersAndIsolatesTenants() throws Exception {
        String id = branch().path("id").asString("");
        mvc.perform(get("/api/v1/branches")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/branches").with(as("PLAYER"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/branches").with(as("COACH")).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Centre\",\"city\":\"Rabat\",\"address\":\"Terrain\"}")).andExpect(status().isForbidden());
        academy = UUID.randomUUID();
        mvc.perform(get("/api/v1/branches").with(as("ADMIN"))).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/branches/" + id).with(as("ADMIN"))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/branches/" + id).with(as("ADMIN"))).andExpect(status().isNotFound());
    }
    @Test void listsOnlyAssignedTeamsForScopedAccounts() throws Exception {
        String first = branch().path("id").asString("");
        String second = postJson("/api/v1/branches", "{\"name\":\"Second\",\"city\":\"Fes\",\"address\":\"Rue A\"}").path("id").asString("");
        String input = "{\"branchId\":\"%s\",\"name\":\"%s\",\"category\":\"U15\",\"season\":\"2026-2027\"}";
        String assigned = postJson("/api/v1/teams", input.formatted(first, "Cadets A")).path("id").asString("");
        postJson("/api/v1/teams", input.formatted(second, "Cadets B"));
        var coach = jwt().jwt(j -> j.subject("coach").claim("academy_id", academy.toString())
                .claim("team_ids", java.util.List.of(assigned, "invalid"))).authorities(new SimpleGrantedAuthority("ROLE_COACH"));

        mvc.perform(get("/api/v1/teams").with(coach)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].id").value(assigned));
        mvc.perform(get("/api/v1/teams").param("branchId", second).with(coach)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/teams").with(as("PARENT"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/teams").with(as("TECHNICAL_DIRECTOR"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }
    @Test void rejectsInvalidInputAndMissingParents() throws Exception {
        mvc.perform(post("/api/v1/branches").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/facilities").with(as("ADMIN")).contentType(MediaType.APPLICATION_JSON).content("{\"branchId\":\"" + UUID.randomUUID() + "\",\"name\":\"Terrain\",\"type\":\"PITCH\",\"capacity\":22}")).andExpect(status().isNotFound());
    }
}
