package com.smartfootball.medical;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

@Component
class MedicalPlayerClient {
    private final RestClient client;
    MedicalPlayerClient(@Value("${sfa.player-service-url:http://localhost:8091}") String url) {
        JdkClientHttpRequestFactory request = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        request.setReadTimeout(Duration.ofSeconds(5));
        client = RestClient.builder().baseUrl(url).requestFactory(request).build();
    }
    UUID teamOf(UUID playerId) {
        JsonNode player = player(playerId);
        return player.path("teamId").isTextual() ? UUID.fromString(player.path("teamId").asText()) : null;
    }
    boolean hasAccessibleTeam(UUID playerId, com.smartfootball.common.security.AccessControl access) {
        JsonNode player = player(playerId);
        for (JsonNode team : player.path("teamIds"))
            if (team.isTextual() && access.canAccessTeam(UUID.fromString(team.asText()))) return true;
        return false;
    }
    private JsonNode player(UUID playerId) {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token))
            throw new org.springframework.security.access.AccessDeniedException("A verified account is required");
        try {
            JsonNode player = client.get().uri("/api/v1/players/{id}", playerId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.getToken().getTokenValue()).retrieve().body(JsonNode.class);
            if (player == null || !player.has("id")) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Player service returned an invalid response");
            return player;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) throw new com.smartfootball.common.api.NotFoundException("Player not found");
            if (ex.getStatusCode().value() == 403) throw new org.springframework.security.access.AccessDeniedException("Player access denied");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Player service is unavailable");
        } catch (org.springframework.web.client.RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Player service is unavailable");
        }
    }
}
