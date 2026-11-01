package com.smartfootball.analytics;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.junit.jupiter.api.Test;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@WebMvcTest(AnalyticsController.class)
@Import(AnalyticsService.class)
class AnalyticsControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean MetricRepository repository;
    @MockitoBean JwtDecoder decoder;

    @Test
    void rejectsAnonymousAccess() throws Exception {
        mvc.perform(get("/api/v1/analytics")).andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsInvalidCreateRequestBeforeCallingService() throws Exception {
        mvc.perform(post("/api/v1/analytics").with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"teamId":null,"metric":"","value":null,"recordedAt":null}
                        """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsUnboundedPagination() throws Exception {
        mvc.perform(get("/api/v1/analytics").with(jwt())
                .param("teamId", "ba108782-32e7-4e12-8fd1-cb9272ce7d2e")
                .param("size", "101"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsNegativePage() throws Exception {
        mvc.perform(get("/api/v1/analytics").with(jwt())
                .param("teamId", "ba108782-32e7-4e12-8fd1-cb9272ce7d2e")
                .param("page", "-1"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsExcessiveOffsetBeforeCallingRepository() throws Exception {
        mvc.perform(get("/api/v1/analytics").with(jwt().jwt(token -> token
                        .claim("realm_access", Map.of("roles", List.of("ADMIN")))))
                .param("teamId", "ba108782-32e7-4e12-8fd1-cb9272ce7d2e")
                .param("page", "2147483647").param("size", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The requested page exceeds the supported offset range"));
        verifyNoInteractions(repository);
    }

    @Test
    void collectionUsesSharedContentContract() throws Exception {
        UUID teamId = UUID.fromString("ba108782-32e7-4e12-8fd1-cb9272ce7d2e");
        TeamMetric metric = new TeamMetric(new CreateMetricRequest(teamId, "distance_km", new BigDecimal("12.5"),
                Instant.parse("2026-10-30T12:00:00Z")));
        when(repository.findByTeamId(eq(teamId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(metric), PageRequest.of(0, 20), 1));
        mvc.perform(get("/api/v1/analytics").with(jwt().jwt(token -> token
                        .claim("realm_access", Map.of("roles", List.of("ADMIN")))))
                .param("teamId", teamId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].metric").value("distance_km"))
                .andExpect(jsonPath("$.items").doesNotExist())
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1));
    }
}
