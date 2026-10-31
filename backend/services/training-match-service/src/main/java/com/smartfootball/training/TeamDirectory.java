package com.smartfootball.training;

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
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class TeamDirectory {
    private final RestClient client;

    @Autowired
    public TeamDirectory(RestClient.Builder builder,
                         @Value("${app.academy-service-url}") String baseUrl) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        client = builder.baseUrl(baseUrl).requestFactory(factory).build();
    }

    TeamDirectory(RestClient client) { this.client = client; }

    public void requireExists(UUID teamId, Jwt jwt) {
        try {
            client.get().uri("/api/v1/teams/{id}", teamId)
                    .headers(headers -> headers.setBearerAuth(jwt.getTokenValue()))
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Team does not exist");
            }
            if (ex.getStatusCode().value() == 401 || ex.getStatusCode().value() == 403) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Team access denied");
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Team directory is unavailable");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Team directory is unavailable");
        }
    }
}
