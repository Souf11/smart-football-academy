package com.smartfootball.player;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class TeamClient {
    private final RestClient client;

    public TeamClient(RestClient.Builder builder, @Value("${app.services.academy-url}") String baseUrl) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(3));
        client = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    public void requireTeam(UUID teamId, String bearerToken) {
        requireActiveTeam(teamId, bearerToken);
    }

    public void requireActiveTeam(UUID teamId, String bearerToken) {
        if (lookup(teamId, bearerToken)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Team is archived; restore it before adding players");
        }
    }

    public void requireExistingTeam(UUID teamId, String bearerToken) {
        lookup(teamId, bearerToken);
    }

    private boolean lookup(UUID teamId, String bearerToken) {
        try {
            JsonNode team = client.get().uri("/api/v1/teams/{id}", teamId)
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve().onStatus(status -> !status.is2xxSuccessful(), (request, response) -> {
                        if (response.getStatusCode().value() == 404) {
                            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Team does not exist");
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
            return team.path("archived").booleanValue();
        } catch (RestClientException ex) {
            throw unavailable();
        }
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Team service returned an unavailable or invalid reference");
    }
}
