package com.smartfootball.academy;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AssignmentPlayerDirectory {
    private final RestClient client;

    public AssignmentPlayerDirectory(RestClient.Builder builder,
            @Value("${PLAYER_SERVICE_URL:http://localhost:19082}") String baseUrl) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(3));
        client = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    public PlayerReference player(UUID id, Jwt jwt) {
        try {
            PlayerReference player = client.get().uri("/api/v1/players/{id}", id)
                    .headers(headers -> headers.setBearerAuth(jwt.getTokenValue()))
                    .retrieve().onStatus(status -> !status.is2xxSuccessful(), (request, response) -> {
                        if (response.getStatusCode().value() == 404) {
                            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assigned player does not exist");
                        }
                        if (response.getStatusCode().value() == 401 || response.getStatusCode().value() == 403) {
                            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Player access denied");
                        }
                        throw unavailable();
                    }).body(PlayerReference.class);
            if (player == null || !id.equals(player.id()) || player.teamId() == null || player.archived() == null) {
                throw unavailable();
            }
            return player;
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Player directory is unavailable");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PlayerReference(UUID id, UUID teamId, Boolean archived) { }
}
