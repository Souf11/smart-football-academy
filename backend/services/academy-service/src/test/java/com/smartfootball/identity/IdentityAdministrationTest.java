package com.smartfootball.identity;

import tools.jackson.databind.ObjectMapper;
import com.smartfootball.academy.AcademyApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import java.util.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = AcademyApplication.class, properties = {
    "spring.datasource.url=jdbc:h2:mem:identity-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "spring.datasource.username=sa", "spring.datasource.password=", "spring.datasource.driver-class-name=org.h2.Driver",
    "sfa.messaging.dispatch-enabled=false", "sfa.security.require-staff-mfa=false", "spring.rabbitmq.listener.simple.auto-startup=false", "sfa.messaging.listeners-enabled=false",
    "sfa.storage.access-key=synthetic-storage", "sfa.storage.secret-key=synthetic-storage-password", "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
class IdentityAdministrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean KeycloakMembershipProvisioner provisioner;
    @MockitoBean com.smartfootball.dashboard.DashboardRemoteClient dashboard;
    final UUID academy = UUID.randomUUID();
    @Test void coachDashboardNeverRequestsFinanceAndRejectsOtherTeams() throws Exception {
        UUID assigned = UUID.randomUUID();
        when(dashboard.read(anyString(), anyString(), anyString())).thenReturn(new com.smartfootball.dashboard.DashboardRemoteClient.Section("ok", Map.of("sessions", 0)));
        var coach = jwt().jwt(j -> j.subject("coach").claim("academy_id", academy.toString()).claim("team_ids", List.of(assigned.toString())))
                .authorities(new SimpleGrantedAuthority("ROLE_COACH"));
        mvc.perform(get("/api/v1/dashboard").param("teamId", assigned.toString()).with(coach))
                .andExpect(status().isOk()).andExpect(jsonPath("$.teamPlayers").value(0)).andExpect(jsonPath("$.finance").doesNotExist());
        verify(dashboard, never()).read(eq("finance"), anyString(), anyString());
        mvc.perform(get("/api/v1/dashboard").param("teamId", UUID.randomUUID().toString()).with(coach)).andExpect(status().isForbidden());
    }
    @Test void dashboardShowsUnavailableDependenciesWithoutInventingFinancialTotals() throws Exception {
        when(dashboard.read(eq("finance"), anyString(), anyString())).thenReturn(new com.smartfootball.dashboard.DashboardRemoteClient.Section("unavailable", null));
        mvc.perform(get("/api/v1/dashboard").with(admin())).andExpect(status().isOk())
                .andExpect(jsonPath("$.finance.status").value("unavailable")).andExpect(jsonPath("$.finance.data").isEmpty());
    }
    private RequestPostProcessor admin() { return jwt().jwt(j -> j.subject("admin").claim("academy_id", academy.toString())).authorities(new SimpleGrantedAuthority("ROLE_ADMIN")); }
    private RequestPostProcessor recipient(String email) { return jwt().jwt(j -> j.subject("new-parent").claim("email", email).claim("email_verified", true)).authorities(new SimpleGrantedAuthority("ROLE_PARENT")); }
    private String invite() throws Exception {
        String body = mvc.perform(post("/api/v1/invitations").with(admin()).contentType("application/json")
                .content("{\"email\":\"parent@example.test\",\"role\":\"PARENT\",\"teamIds\":[],\"playerIds\":[]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("acceptancePath").asString("");
    }
    @Test void invitationRequiresVerifiedMatchingIdentityAndIsSingleUse() throws Exception {
        String path = invite();
        mvc.perform(post(path).with(recipient("stranger@example.test"))).andExpect(status().isForbidden());
        mvc.perform(post(path).with(recipient("parent@example.test"))).andExpect(status().isOk()).andExpect(jsonPath("$.acceptedAt").isNotEmpty());
        mvc.perform(post(path).with(recipient("parent@example.test"))).andExpect(status().isOk());
        verify(provisioner, times(1)).assign(eq("new-parent"), eq("parent@example.test"), eq("PARENT"), eq(List.of()), eq(List.of()));
    }
    @Test void revokedInvitationCannotBeAccepted() throws Exception {
        String path = invite();
        String list = mvc.perform(get("/api/v1/invitations").with(admin())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(list).path("content").get(0).path("id").asString("");
        mvc.perform(delete("/api/v1/invitations/{id}", id).with(admin())).andExpect(status().isNoContent());
        mvc.perform(post(path).with(recipient("parent@example.test"))).andExpect(status().isConflict());
        verifyNoInteractions(provisioner);
    }
    @Test void seasonAndAcademySettingsCheckDatesAndOptimisticVersions() throws Exception {
        String season = mvc.perform(post("/api/v1/seasons").with(admin()).contentType("application/json")
                .content("{\"name\":\"2026-2027\",\"startsOn\":\"2026-08-01\",\"endsOn\":\"2027-07-01\",\"active\":true}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(season).path("id").asString("");
        String settings = "{\"name\":\"Academy\",\"timezone\":\"Africa/Casablanca\",\"language\":\"fr\",\"rawVideoRetentionDays\":365,\"currentSeasonId\":\"" + id + "\"}";
        mvc.perform(put("/api/v1/settings/academy").with(admin()).contentType("application/json").content(settings)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        mvc.perform(put("/api/v1/settings/academy").with(admin()).contentType("application/json").content(settings)).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/seasons").with(admin()).contentType("application/json")
                .content("{\"name\":\"invalid\",\"startsOn\":\"2027-08-01\",\"endsOn\":\"2026-07-01\",\"active\":true}"))
                .andExpect(status().isBadRequest());
    }
    @Test void unassignedIdentityCanReadOwnClaimsButCannotReadAcademyData() throws Exception {
        mvc.perform(get("/api/v1/auth/me").with(recipient("parent@example.test"))).andExpect(status().isOk()).andExpect(jsonPath("$.sub").value("new-parent"));
        mvc.perform(get("/api/v1/settings/profile").with(recipient("parent@example.test"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auth/config")).andExpect(status().isOk()).andExpect(jsonPath("$.pkce").value("S256"));
    }
    @Test void verifiedCoachProfileMatchesFrontendShapeAndPreservesOidcClaims() throws Exception {
        UUID team = UUID.randomUUID();
        var coach = jwt().jwt(j -> j.subject("verified-coach").claim("academy_id", academy.toString())
                .claim("given_name", "Karim").claim("family_name", "Bennani").claim("email", "coach@example.test")
                .claim("phone_number", "+212612345678").claim("team_ids", List.of(team.toString()))
                .claim("acr", "2").claim("passwordHash", "must-not-be-reflected"))
                .authorities(new SimpleGrantedAuthority("ROLE_COACH"));
        mvc.perform(get("/api/v1/auth/me").with(coach)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("verified-coach")).andExpect(jsonPath("$.sub").value("verified-coach"))
                .andExpect(jsonPath("$.firstName").value("Karim")).andExpect(jsonPath("$.given_name").value("Karim"))
                .andExpect(jsonPath("$.lastName").value("Bennani")).andExpect(jsonPath("$.phone").value("+212612345678"))
                .andExpect(jsonPath("$.role").value("coach")).andExpect(jsonPath("$.teamIds[0]").value(team.toString()))
                .andExpect(jsonPath("$.requiresTwoFactor").value(false)).andExpect(jsonPath("$.staffMfaRequired").value(true))
                .andExpect(jsonPath("$.mfaVerified").value(true)).andExpect(jsonPath("$.accessReady").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }
    @Test void profileDistinguishesPendingMfaFromStaffWhoAlreadyCompletedOtp() throws Exception {
        var pending = jwt().jwt(j -> j.subject("coach").claim("academy_id", academy.toString()).claim("acr", "1"))
                .authorities(new SimpleGrantedAuthority("ROLE_COACH"));
        mvc.perform(get("/api/v1/auth/me").with(pending)).andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresTwoFactor").value(true)).andExpect(jsonPath("$.mfaVerified").value(false))
                .andExpect(jsonPath("$.accessReady").value(false));
        var completed = jwt().jwt(j -> j.subject("coach").claim("academy_id", academy.toString()).claim("acr", "1").claim("amr", List.of("pwd", "otp")))
                .authorities(new SimpleGrantedAuthority("ROLE_COACH"));
        mvc.perform(get("/api/v1/auth/me").with(completed)).andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresTwoFactor").value(false)).andExpect(jsonPath("$.accessReady").value(true));
    }
    @Test void unassignedAccountCanLoadConfigurationAndIsNotPresentedAsReady() throws Exception {
        var parent = recipient("parent@example.test");
        mvc.perform(get("/api/v1/auth/config").with(parent)).andExpect(status().isOk()).andExpect(jsonPath("$.pkce").value("S256"));
        mvc.perform(get("/api/v1/auth/me").with(parent)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("parent")).andExpect(jsonPath("$.teamIds").isEmpty())
                .andExpect(jsonPath("$.requiresAcademyAssignment").value(true)).andExpect(jsonPath("$.accessReady").value(false));
    }
    @Test void profileUsesTrustedRolePrecedenceAndDoesNotCollapseTechnicalDirectorToCoach() throws Exception {
        var director = jwt().jwt(j -> j.subject("director").claim("academy_id", academy.toString()).claim("acr", "2"))
                .authorities(new SimpleGrantedAuthority("ROLE_PARENT"), new SimpleGrantedAuthority("ROLE_COACH"), new SimpleGrantedAuthority("ROLE_TECHNICAL_DIRECTOR"));
        mvc.perform(get("/api/v1/auth/me").queryParam("role", "admin").header("X-User-Roles", "ADMIN").with(director))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("technical_director"))
                .andExpect(jsonPath("$.roles[0]").value("technical_director")).andExpect(jsonPath("$.roles[1]").value("coach"))
                .andExpect(jsonPath("$.roles[2]").value("parent"));
    }
    @Test void transientProvisioningFailureLeavesInvitationRetryable() throws Exception {
        String path = invite();
        doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Identity provider unavailable"))
                .doNothing().when(provisioner).assign(anyString(), anyString(), anyString(), anyList(), anyList());
        mvc.perform(post(path).with(recipient("parent@example.test"))).andExpect(status().isServiceUnavailable());
        mvc.perform(post(path).with(recipient("parent@example.test"))).andExpect(status().isOk()).andExpect(jsonPath("$.acceptedAt").isNotEmpty());
        verify(provisioner, times(2)).assign(eq("new-parent"), eq("parent@example.test"), eq("PARENT"), eq(List.of()), eq(List.of()));
    }
    @Test void unverifiedEmailAndDifferentAcademyCannotAcceptInvitation() throws Exception {
        String path = invite();
        var unverified = jwt().jwt(j -> j.subject("new-parent").claim("email", "parent@example.test").claim("email_verified", false))
                .authorities(new SimpleGrantedAuthority("ROLE_PARENT"));
        mvc.perform(post(path).with(unverified)).andExpect(status().isForbidden());
        var otherAcademy = jwt().jwt(j -> j.subject("new-parent").claim("email", "parent@example.test").claim("email_verified", true)
                .claim("academy_id", UUID.randomUUID().toString())).authorities(new SimpleGrantedAuthority("ROLE_PARENT"));
        mvc.perform(post(path).with(otherAcademy)).andExpect(status().isForbidden());
        verifyNoInteractions(provisioner);
    }
    @Test void invitationAdministrationCannotBeEscalatedByAParent() throws Exception {
        var parent = jwt().jwt(j -> j.subject("parent").claim("academy_id", academy.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_PARENT"));
        mvc.perform(post("/api/v1/invitations").with(parent).contentType("application/json")
                .content("{\"email\":\"parent@example.test\",\"role\":\"ADMIN\",\"teamIds\":[],\"playerIds\":[]}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/invitations").with(parent)).andExpect(status().isForbidden());
        verifyNoInteractions(provisioner);
    }
    @Test void missingProvisionerSecretFailsClosedWithoutMakingAnIdentityRequest() {
        var unconfigured = new KeycloakMembershipProvisioner("http://127.0.0.1:1", "smart-football-realm", "sfa-provisioner", "");
        assertThatThrownBy(() -> unconfigured.assign("subject", "parent@example.test", "PARENT", List.of(), List.of()))
                .isInstanceOfSatisfying(org.springframework.web.server.ResponseStatusException.class,
                        failure -> org.assertj.core.api.Assertions.assertThat(failure.getStatusCode()).isEqualTo(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));
    }
}
