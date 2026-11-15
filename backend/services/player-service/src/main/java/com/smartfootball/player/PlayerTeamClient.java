package com.smartfootball.player;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.security.AccessControl;
import com.smartfootball.common.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

/** Verify team ownership locally when embedded; retain the authorized API for standalone deployment. */
@Component
class PlayerTeamClient {
    private final RestClient client;
    private final boolean embedded;
    private final JdbcTemplate jdbc;
    private final AccessControl access;
    PlayerTeamClient(@Value("${sfa.academy-service-url:${sfa.player-service-url:http://localhost:8091}}") String url,
                     @Value("${sfa.player.embedded:false}") boolean embedded, JdbcTemplate jdbc, AccessControl access) {
        var request = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        request.setReadTimeout(Duration.ofSeconds(5));
        client = RestClient.builder().baseUrl(url).requestFactory(request).build();
        this.embedded = embedded;
        this.jdbc = jdbc;
        this.access = access;
    }
    void requireTeam(UUID teamId) {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken authentication)
                || !authentication.isAuthenticated())
            throw new AccessDeniedException("A verified account is required");
        if (embedded) {
            if (!access.canAccessTeam(teamId)) throw new AccessDeniedException("Team assignment is not permitted");
            Long matches = jdbc.queryForObject("select count(*) from teams where academy_id = ? and id = ?",
                    Long.class, TenantContext.requireAcademyId(), teamId);
            if (matches == null || matches == 0) throw new NotFoundException("Team not found in this academy");
            return;
        }
        try {
            JsonNode response = client.get().uri("/api/v1/teams/{id}", teamId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + authentication.getToken().getTokenValue())
                    .retrieve().body(JsonNode.class);
            if (response == null || !teamId.toString().equals(response.path("id").asText()))
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Academy returned an invalid team response");
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) throw new NotFoundException("Team not found in this academy");
            if (ex.getStatusCode().value() == 403) throw new AccessDeniedException("Team assignment is not permitted");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Academy team verification is unavailable");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Academy team verification is unavailable");
        }
    }
}
