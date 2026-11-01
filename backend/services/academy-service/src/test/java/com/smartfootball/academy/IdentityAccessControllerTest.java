package com.smartfootball.academy;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(IdentityAccessController.class)
@Import(IdentityAccessService.class)
class IdentityAccessControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean IdentityAdminClient identities;
    @MockitoBean AcademyService academies;
    @MockitoBean AssignmentPlayerDirectory players;
    @MockitoBean JwtDecoder decoder;

    @Test
    void assignmentManagementRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/v1/access/users/" + UUID.randomUUID() + "/assignments"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(identities, academies, players);
    }

    @Test
    void coachCannotReadOrWriteAssignments() throws Exception {
        String path = "/api/v1/access/users/" + UUID.randomUUID() + "/assignments";
        mvc.perform(get(path).with(jwt().jwt(token -> token.claim("realm_access", Map.of("roles", List.of("COACH"))))))
                .andExpect(status().isForbidden());
        mvc.perform(put(path).with(jwt().jwt(token -> token.claim("realm_access", Map.of("roles", List.of("COACH")))))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"teamIds\":[],\"playerIds\":[]}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(identities, academies, players);
    }

    @Test
    void assignmentGetReturnsOnlySubjectAndMemberships() throws Exception {
        UUID subject = UUID.randomUUID();
        when(identities.read(subject)).thenReturn(new UserAssignments(subject.toString(), Set.of(), Set.of()));
        mvc.perform(get("/api/v1/access/users/" + subject + "/assignments")
                        .with(jwt().jwt(token -> token.claim("realm_access", Map.of("roles", List.of("ADMIN"))))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subject").value(subject.toString()))
                .andExpect(jsonPath("$.teamIds").isArray()).andExpect(jsonPath("$.playerIds").isArray())
                .andExpect(jsonPath("$.email").doesNotExist()).andExpect(jsonPath("$.roles").doesNotExist());
    }

    @Test
    void invalidAssignmentBodyIsRejectedBeforeClientsAreCalled() throws Exception {
        mvc.perform(put("/api/v1/access/users/" + UUID.randomUUID() + "/assignments")
                        .with(jwt().jwt(token -> token.claim("realm_access", Map.of("roles", List.of("ADMIN")))))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"teamIds\":[\"not-a-uuid\"],\"playerIds\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/access/users/" + UUID.randomUUID() + "/assignments")
                        .with(jwt().jwt(token -> token.claim("realm_access", Map.of("roles", List.of("ADMIN")))))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"teamIds\":null,\"playerIds\":[]}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(identities, academies, players);
    }

    @Test
    void meReturnsOnlyTheAuthenticatedSubjectsVerifiedClaims() throws Exception {
        UUID team = UUID.randomUUID();
        mvc.perform(get("/api/v1/access/me").with(jwt().jwt(token -> token.subject("own-subject")
                        .claim("team_ids", List.of(team.toString())).claim("player_ids", List.of()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subject").value("own-subject"))
                .andExpect(jsonPath("$.teamIds[0]").value(team.toString()))
                .andExpect(jsonPath("$.email").doesNotExist()).andExpect(jsonPath("$.roles").doesNotExist());
        verifyNoInteractions(identities, academies, players);
    }
}
