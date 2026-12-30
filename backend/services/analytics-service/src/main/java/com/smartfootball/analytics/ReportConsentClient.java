package com.smartfootball.analytics;

import tools.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Rechecks the authoritative consent history so revocation does not depend on broker delivery. */
@Component
class ReportConsentClient {
    private final RestClient client;
    ReportConsentClient(@Value("${sfa.player-service-url:http://localhost:8091}") String baseUrl) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var factory = new JdkClientHttpRequestFactory(http); factory.setReadTimeout(Duration.ofSeconds(3));
        client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }
    boolean allowed(UUID playerId) {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt)) return false;
        try {
            JsonNode history = client.get().uri(uri -> uri.path("/api/v1/players/{id}/consents")
                    .queryParam("size", 100).queryParam("sort", "recordedAt,desc").build(playerId))
                    .headers(h -> h.setBearerAuth(jwt.getToken().getTokenValue())).retrieve().body(JsonNode.class);
            if (history == null || !history.path("content").isArray()) return false;
            Map<String, Boolean> latest = new HashMap<>();
            for (JsonNode consent : history.path("content")) {
                if (consent.path("playerId").asString("").equals(playerId.toString()))
                    latest.putIfAbsent(consent.path("purpose").asString(""), consent.path("granted").asBoolean(false));
            }
            return Boolean.TRUE.equals(latest.get("VIDEO_CAPTURE")) && Boolean.TRUE.equals(latest.get("AI_ANALYSIS"));
        } catch (Exception ex) { return false; }
    }
    void requireTeamMembership(UUID playerId, UUID teamId) {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt))
            throw new ResponseStatusException(FORBIDDEN, "A verified coach JWT is required");
        try {
            JsonNode player = client.get().uri("/api/v1/players/{id}", playerId)
                    .headers(h -> h.setBearerAuth(jwt.getToken().getTokenValue())).retrieve().body(JsonNode.class);
            if (player == null || !player.path("teamId").asString("").equals(teamId.toString()))
                throw new ResponseStatusException(BAD_REQUEST, "The identified player does not belong to this team");
        } catch (ResponseStatusException ex) { throw ex; }
        catch (Exception ex) { throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Unable to verify identified player membership", ex); }
    }
}
