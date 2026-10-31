package com.smartfootball.common.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises the reusable HTTP contract through the production filters and advice. */
@SpringBootTest(classes = BackendHttpContractTest.TestApplication.class, properties = {
    "spring.application.name=contract-test",
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://identity.example/realm",
    "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://identity.example/realm/certs",
    "app.security.audience=sfa-backend"
})
@AutoConfigureMockMvc
class BackendHttpContractTest {
    @Autowired MockMvc http;
    @MockitoBean JwtDecoder decoder;

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableBackendApi
    @Import(TestController.class)
    static class TestApplication { }

    @BeforeEach
    void acceptedTokens() {
        when(decoder.decode("coach")).thenReturn(token("coach", "COACH"));
        when(decoder.decode("admin")).thenReturn(token("admin", "ADMIN"));
        when(decoder.decode("invalid")).thenThrow(new BadJwtException("Internal verifier detail"));
    }

    @Test
    void healthAndApiContractArePublicButBusinessOperationsRequireBearer() throws Exception {
        http.perform(get("/actuator/health"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        http.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
        http.perform(get("/api/test/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void invalidBearerReturnsPublicAuthenticationError() throws Exception {
        String response = http.perform(get("/api/test/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("A valid bearer access token is required"))
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain("Internal verifier detail");
    }

    @Test
    void managementOperationsUseVerifiedKeycloakRealmRoles() throws Exception {
        http.perform(get("/actuator/info").header(HttpHeaders.AUTHORIZATION, "Bearer coach"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Access to this operation is not permitted"));
        http.perform(get("/actuator/info").header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
                .andExpect(status().isOk());
        http.perform(get("/api/test/profile").header(HttpHeaders.AUTHORIZATION, "Bearer coach"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Example player"));
    }

    @Test
    void validationReportsFieldErrorsUsingProblemDetails() throws Exception {
        http.perform(post("/api/test/profile").header(HttpHeaders.AUTHORIZATION, "Bearer coach")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \",\"teamId\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.teamId").exists());
    }

    @Test
    void missingInvalidAndForbiddenDomainOperationsHaveConsistentStatuses() throws Exception {
        http.perform(get("/api/test/failure/missing").header(HttpHeaders.AUTHORIZATION, "Bearer coach"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Player not found"));
        http.perform(get("/api/test/failure/invalid").header(HttpHeaders.AUTHORIZATION, "Bearer coach"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Team is required"));
        http.perform(get("/api/test/failure/forbidden").header(HttpHeaders.AUTHORIZATION, "Bearer coach"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.detail").value("Team access denied"));
    }

    @Test
    void databaseConflictIsSanitizedBeforeItReachesClients() throws Exception {
        String response = http.perform(get("/api/test/failure/conflict")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer coach"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("This request conflicts with existing data or a referenced resource"))
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain("INSERT", "private_players", "constraint", "jdbc:");
    }

    private static Jwt token(String value, String role) {
        return Jwt.withTokenValue(value).header("alg", "RS256").subject("verified-user")
                .issuedAt(Instant.now().minusSeconds(1)).expiresAt(Instant.now().plusSeconds(60))
                .issuer("https://identity.example/realm").audience(List.of("sfa-backend"))
                .claim("realm_access", Map.of("roles", List.of(role))).build();
    }

    @RestController
    static class TestController {
        @GetMapping("/actuator/health")
        Map<String, String> health() { return Map.of("status", "UP"); }

        @GetMapping("/actuator/info")
        Map<String, String> info() { return Map.of("service", "example"); }

        @GetMapping("/api/test/profile")
        Map<String, String> profile() { return Map.of("name", "Example player"); }

        @PostMapping("/api/test/profile")
        ProfileRequest create(@Valid @RequestBody ProfileRequest request) { return request; }

        @GetMapping("/api/test/failure/{kind}")
        void failure(@PathVariable String kind) {
            switch (kind) {
                case "missing" -> throw new NoSuchElementException("Player not found");
                case "invalid" -> throw new IllegalArgumentException("Team is required");
                case "forbidden" -> throw new AccessDeniedException("Team access denied");
                case "conflict" -> throw new DataIntegrityViolationException(
                        "INSERT private_players failed: constraint private_name_key at jdbc:postgresql://internal");
                default -> throw new IllegalArgumentException("Unknown operation");
            }
        }
    }

    record ProfileRequest(@NotBlank String name, @NotNull UUID teamId) { }
}
