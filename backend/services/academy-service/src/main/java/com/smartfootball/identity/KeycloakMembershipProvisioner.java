package com.smartfootball.identity;

import com.smartfootball.common.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import java.time.Duration;
import java.util.*;

/** Privileged identity changes use a server-side service account; passwords stay in Keycloak. */
@Component
class KeycloakMembershipProvisioner {
    private final RestClient client;
    private final String realm, clientId, clientSecret;
    KeycloakMembershipProvisioner(@Value("${sfa.identity.admin-url:http://localhost:8081}") String baseUrl,
            @Value("${sfa.identity.realm:smart-football-realm}") String realm,
            @Value("${sfa.identity.client-id:sfa-provisioner}") String clientId,
            @Value("${sfa.identity.client-secret:}") String clientSecret) {
        if (!realm.matches("[A-Za-z0-9_-]+")) throw new IllegalArgumentException("Invalid identity realm.");
        var factory = new SimpleClientHttpRequestFactory(); factory.setConnectTimeout(Duration.ofSeconds(2)); factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.realm = realm; this.clientId = clientId; this.clientSecret = clientSecret;
    }
    @SuppressWarnings("unchecked")
    void assign(String subject, String email, String role, List<UUID> teams, List<UUID> players) {
        if (clientSecret.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Identity provisioning is not configured.");
        if (!subject.matches("[A-Za-z0-9_-]{1,255}")) throw new IllegalArgumentException("Invalid account identifier.");
        try {
            var form = new LinkedMultiValueMap<String, String>(); form.add("grant_type", "client_credentials"); form.add("client_id", clientId); form.add("client_secret", clientSecret);
            Map<String, Object> token = client.post().uri("/realms/{realm}/protocol/openid-connect/token", realm)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(Map.class);
            if (token == null || !(token.get("access_token") instanceof String bearer)) throw new RestClientException("Missing service token.");
            Map<String, Object> existing = client.get().uri("/admin/realms/{realm}/users/{subject}", realm, subject)
                    .headers(h -> h.setBearerAuth(bearer)).retrieve().body(Map.class);
            if (existing == null || !Boolean.TRUE.equals(existing.get("emailVerified")) || !email.equalsIgnoreCase(String.valueOf(existing.get("email"))))
                throw new org.springframework.security.access.AccessDeniedException("A verified matching Keycloak email is required.");
            Map<String, Object> attributes = new HashMap<>((Map<String, Object>)existing.getOrDefault("attributes", Map.of()));
            String academy = TenantContext.requireAcademyId().toString();
            Object prior = attributes.get("academy_id");
            if (prior instanceof List<?> values && !values.isEmpty() && !values.contains(academy))
                throw new org.springframework.security.access.AccessDeniedException("The account belongs to another academy.");
            attributes.put("academy_id", List.of(academy));
            attributes.put("team_ids", teams.stream().map(UUID::toString).toList());
            attributes.put("player_ids", players.stream().map(UUID::toString).toList());
            // Keycloak replaces omitted profile fields in an admin PUT.
            var updatedProfile = new HashMap<String, Object>();
            for (String field : List.of("username", "email", "emailVerified", "firstName", "lastName")) {
                if (existing.get(field) != null) updatedProfile.put(field, existing.get(field));
            }
            updatedProfile.put("attributes", attributes);
            Map<String, Object> roleRepresentation = client.get().uri("/admin/realms/{realm}/roles/{role}", realm, role)
                    .headers(h -> h.setBearerAuth(bearer)).retrieve().body(Map.class);
            if (roleRepresentation == null) throw new RestClientException("Missing identity role.");
            // Revoke password-only sessions before any role upgrade, including partial remote failures.
            client.post().uri("/admin/realms/{realm}/users/{subject}/logout", realm, subject)
                    .headers(h -> h.setBearerAuth(bearer)).retrieve().toBodilessEntity();
            client.put().uri("/admin/realms/{realm}/users/{subject}", realm, subject).headers(h -> h.setBearerAuth(bearer))
                    .body(updatedProfile).retrieve().toBodilessEntity();
            client.post().uri("/admin/realms/{realm}/users/{subject}/role-mappings/realm", realm, subject)
                    .headers(h -> h.setBearerAuth(bearer)).body(List.of(roleRepresentation)).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The identity provider could not apply this invitation. It can be retried.");
        }
    }
}
