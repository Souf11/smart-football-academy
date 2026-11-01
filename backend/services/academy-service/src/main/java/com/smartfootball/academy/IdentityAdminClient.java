package com.smartfootball.academy;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class IdentityAdminClient {
    private final RestClient client;
    private final String realm;
    private final String secret;

    public IdentityAdminClient(RestClient.Builder builder,
            @Value("${KEYCLOAK_ADMIN_URL:http://localhost:19090}") String baseUrl,
            @Value("${KEYCLOAK_REALM:smart-football-realm}") String realm,
            @Value("${IDENTITY_ADMIN_CLIENT_SECRET:}") String secret) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(3));
        client = builder.baseUrl(baseUrl).requestFactory(factory).build();
        this.realm = realm;
        this.secret = secret;
    }

    public UserAssignments read(UUID subject) {
        JsonNode user = user(subject, token());
        return new UserAssignments(subject.toString(), ids(user.path("attributes").path("team_ids")),
                ids(user.path("attributes").path("player_ids")));
    }

    public UserAssignments replace(UUID subject, AccessAssignmentsRequest assignments) {
        String token = token();
        JsonNode user = user(subject, token);
        JsonNode current = user.get("attributes");
        if (current != null && !current.isNull() && !current.isObject()) {
            throw unavailable();
        }
        ObjectNode attributes = current != null && current.isObject()
                ? ((ObjectNode) current).deepCopy() : JsonNodeFactory.instance.objectNode();
        attributes.set("team_ids", uuidArray(assignments.teamIds()));
        attributes.set("player_ids", uuidArray(assignments.playerIds()));
        ObjectNode update = JsonNodeFactory.instance.objectNode();
        update.set("attributes", attributes);
        try {
            client.put().uri("/admin/realms/{realm}/users/{subject}", realm, subject)
                    .headers(headers -> headers.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON).body(update)
                    .retrieve().onStatus(status -> !status.is2xxSuccessful(), (request, response) -> {
                        if (response.getStatusCode().value() == 404) {
                            throw missing();
                        }
                        throw unavailable();
                    }).toBodilessEntity();
        } catch (RestClientException exception) {
            throw unavailable();
        }
        return new UserAssignments(subject.toString(), assignments.teamIds(), assignments.playerIds());
    }

    private String token() {
        if (secret == null || secret.isBlank() || secret.contains("${")) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Identity assignment administration is not configured");
        }
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", "sfa-identity-admin");
        form.add("client_secret", secret);
        try {
            ServiceToken token = client.post().uri("/realms/{realm}/protocol/openid-connect/token", realm)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                    .retrieve().onStatus(status -> !status.is2xxSuccessful(), (request, response) -> {
                        throw unavailable();
                    }).body(ServiceToken.class);
            if (token == null || token.accessToken() == null || token.accessToken().isBlank()) {
                throw unavailable();
            }
            return token.accessToken();
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    private JsonNode user(UUID subject, String token) {
        try {
            JsonNode user = client.get().uri("/admin/realms/{realm}/users/{subject}", realm, subject)
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve().onStatus(status -> !status.is2xxSuccessful(), (request, response) -> {
                        if (response.getStatusCode().value() == 404) {
                            throw missing();
                        }
                        throw unavailable();
                    }).body(JsonNode.class);
            if (user == null || !user.isObject() || !subject.toString().equals(user.path("id").asText())) {
                throw unavailable();
            }
            return user;
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    private com.fasterxml.jackson.databind.node.ArrayNode uuidArray(Set<UUID> ids) {
        var array = JsonNodeFactory.instance.arrayNode();
        ids.stream().map(UUID::toString).sorted().forEach(array::add);
        return array;
    }

    private Set<UUID> ids(JsonNode values) {
        Set<UUID> result = new HashSet<>();
        if (values.isArray()) {
            values.forEach(value -> {
                if (value.isTextual()) {
                    try {
                        result.add(UUID.fromString(value.asText()));
                    } catch (IllegalArgumentException ignored) {
                        // Malformed stored attributes never grant access.
                    }
                }
            });
        }
        return result;
    }

    private ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Identity subject not found");
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Identity administration is unavailable");
    }

    private record ServiceToken(@JsonProperty("access_token") String accessToken) { }
}
