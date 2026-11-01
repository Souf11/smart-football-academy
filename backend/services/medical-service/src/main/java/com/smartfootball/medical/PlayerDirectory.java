package com.smartfootball.medical;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
class PlayerDirectory {
    private final RestClient client;

    @Autowired
    PlayerDirectory(RestClient.Builder builder, @Value("${app.services.player-url}") String baseUrl) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        client = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    PlayerDirectory(RestClient client) { this.client = client; }

    void requirePlayer(UUID playerId, UUID teamId, Jwt jwt) {
        try {
            var response = client.get().uri("/api/v1/players/{id}", playerId)
                    .headers(headers -> headers.setBearerAuth(jwt.getTokenValue()))
                    .retrieve().toEntity(JsonNode.class);
            JsonNode body = response.getBody();
            if (!response.getStatusCode().is2xxSuccessful() || body == null || !body.isObject()
                    || !body.path("id").isTextual() || !body.path("teamId").isTextual()
                    || !body.path("archived").isBoolean()) {
                throw unavailable();
            }
            UUID actualPlayer;
            UUID actualTeam;
            try {
                actualPlayer = UUID.fromString(body.path("id").asText());
                actualTeam = UUID.fromString(body.path("teamId").asText());
            } catch (IllegalArgumentException ex) {
                throw unavailable();
            }
            if (!playerId.equals(actualPlayer)) { throw unavailable(); }
            if (!teamId.equals(actualTeam)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Player does not belong to this team");
            }
            if (body.path("archived").booleanValue()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived players cannot receive new records");
            }
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Player does not exist");
            }
            if (ex.getStatusCode().value() == 401 || ex.getStatusCode().value() == 403) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Player access denied");
            }
            throw unavailable();
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Player directory is unavailable");
    }
}
