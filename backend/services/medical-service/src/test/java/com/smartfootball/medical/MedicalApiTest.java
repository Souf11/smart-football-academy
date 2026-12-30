package com.smartfootball.medical;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = MedicalApplication.class) @AutoConfigureMockMvc @ActiveProfiles("test")
class MedicalApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean MedicalPlayerClient players;
    UUID academy, player, team;
    @BeforeEach void setup() { academy = UUID.randomUUID(); player = UUID.randomUUID(); team = UUID.randomUUID(); when(players.teamOf(any())).thenReturn(team); }
    RequestPostProcessor as(String role) { return as(role, List.of(), List.of()); }
    RequestPostProcessor as(String role, List<UUID> teams, List<UUID> family) {
        return jwt().jwt(j -> j.subject("test-" + role).claim("academy_id", academy.toString()).claim("team_ids", teams.stream().map(UUID::toString).toList())
                .claim("player_ids", family.stream().map(UUID::toString).toList())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
    String base() { return "/api/v1/medical/players/" + player; }
    String injuryBody() { return "{\"teamId\":\"" + team + "\",\"injuredOn\":\"2026-01-01\",\"status\":\"ACTIVE\",\"diagnosis\":\"Confidential diagnosis\",\"treatment\":\"Private treatment\",\"returnProtocol\":\"Physio protocol\"}"; }
    JsonNode injury() throws Exception {
        return mapper.readTree(mvc.perform(post(base() + "/injuries").with(as("MEDICAL")).contentType(MediaType.APPLICATION_JSON).content(injuryBody())).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }
    @Test void encryptsClinicalFieldsAndAuditsAuthorizedReads() throws Exception {
        String id = injury().path("id").asString("");
        String encrypted = jdbc.queryForObject("select diagnosis from injuries where id = ?", String.class, UUID.fromString(id));
        assertThat(encrypted).startsWith("v1:").doesNotContain("Confidential");
        mvc.perform(get(base() + "/injuries/" + id).with(as("MEDICAL"))).andExpect(status().isOk()).andExpect(jsonPath("$.diagnosis").value("Confidential diagnosis"));
        mvc.perform(get(base() + "/audit").with(as("MEDICAL"))).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
    }
    @Test void excludesAdministratorsCoachesAndOtherFamiliesFromClinicalDetails() throws Exception {
        injury();
        for (String role : List.of("ADMIN", "TECHNICAL_DIRECTOR", "COACH", "PARENT", "PLAYER"))
            mvc.perform(get(base() + "/injuries").with(as(role))).andExpect(status().isForbidden());
        mvc.perform(get(base() + "/injuries").with(as("PARENT", List.of(), List.of(player)))).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].diagnosis").value("Confidential diagnosis"));
    }
    @Test void sharesOnlyAvailabilityWithTheAssignedCoach() throws Exception {
        mvc.perform(put(base() + "/availability").with(as("MEDICAL")).contentType(MediaType.APPLICATION_JSON).content("{\"teamId\":\"" + team + "\",\"status\":\"UNAVAILABLE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UNAVAILABLE"));
        mvc.perform(get(base() + "/availability").with(as("COACH"))).andExpect(status().isForbidden());
        mvc.perform(get(base() + "/availability").with(as("COACH", List.of(team), List.of()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNAVAILABLE")).andExpect(jsonPath("$.diagnosis").doesNotExist());
        mvc.perform(get(base() + "/availability").with(as("ADMIN"))).andExpect(status().isForbidden());
    }
    @Test void validatesWorkloadAndCalculatesSessionRpeWithoutInventingPredictions() throws Exception {
        String date = LocalDate.now().toString(); UUID session = UUID.randomUUID();
        String load = "{\"sessionId\":\"" + session + "\",\"trainedOn\":\"" + date + "\",\"durationMinutes\":60,\"perceivedExertion\":8}";
        mvc.perform(post(base() + "/loads").with(as("MEDICAL")).contentType(MediaType.APPLICATION_JSON).content(load)).andExpect(status().isCreated()).andExpect(jsonPath("$.sessionRpeLoad").value(480));
        mvc.perform(post(base() + "/loads").with(as("MEDICAL")).contentType(MediaType.APPLICATION_JSON).content(load)).andExpect(status().isConflict());
        mvc.perform(get(base() + "/load-summary").param("through", date).with(as("MEDICAL"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.acute7Days").value(480)).andExpect(jsonPath("$.chronicWeeklyAverage28Days").value(120.0)).andExpect(jsonPath("$.acuteChronicRatio").value(4.0));
        mvc.perform(post(base() + "/loads").with(as("MEDICAL")).contentType(MediaType.APPLICATION_JSON).content(load.replace(":8}", ":11}"))).andExpect(status().isBadRequest());
    }
    @Test void rejectsCrossTenantIdentifiersAndStaleClinicalUpdates() throws Exception {
        String id = injury().path("id").asString(""); String url = base() + "/injuries/" + id;
        String update = injuryBody().replace("}", ",\"version\":0}").replace("Private treatment", "Changed treatment");
        mvc.perform(put(url).with(as("MEDICAL")).contentType(MediaType.APPLICATION_JSON).content(update)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(put(url).with(as("MEDICAL")).contentType(MediaType.APPLICATION_JSON).content(update)).andExpect(status().isConflict());
        academy = UUID.randomUUID();
        mvc.perform(get(url).with(as("MEDICAL"))).andExpect(status().isNotFound());
        mvc.perform(get(base() + "/injuries").with(as("MEDICAL"))).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }
}
