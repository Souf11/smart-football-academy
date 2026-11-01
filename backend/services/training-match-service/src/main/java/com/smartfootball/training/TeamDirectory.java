package com.smartfootball.training;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class TeamDirectory {
    private final RestClient client;

    @Autowired
    public TeamDirectory(RestClient.Builder builder,
                         @Value("${app.academy-service-url}") String baseUrl) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        client = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    TeamDirectory(RestClient client) { this.client = client; }

    public void requireExists(UUID teamId, Jwt jwt) {
        requireActiveExists(teamId, jwt);
    }

    public void requireActiveExists(UUID teamId, Jwt jwt) {
        try {
            JsonNode team = client.get().uri("/api/v1/teams/{id}", teamId)
                    .headers(headers -> headers.setBearerAuth(jwt.getTokenValue()))
                    .retrieve().onStatus(status -> !status.is2xxSuccessful(), (request, response) -> {
                        if (response.getStatusCode().value() == 404) {
                            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Team does not exist");
                        }
                        if (response.getStatusCode().value() == 401 || response.getStatusCode().value() == 403) {
                            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Team access denied");
                        }
                        throw unavailable();
                    }).body(JsonNode.class);
            if (team == null || !team.isObject() || !team.path("id").isTextual()
                    || !teamId.toString().equals(team.path("id").textValue()) || !team.path("archived").isBoolean()) {
                throw unavailable();
            }
            if (team.path("archived").booleanValue()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Team is archived; restore it before scheduling new activities");
            }
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Team directory returned an unavailable or invalid reference");
    }
}
