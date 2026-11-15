package com.smartfootball.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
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

/** Resolve invoice references through the player API with the caller's verified academy scope. */
@Component
class PaymentPlayerClient {
    private final RestClient client;

    @Autowired
    PaymentPlayerClient(@Value("${sfa.player-service-url:http://localhost:8091}") String url) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var request = new JdkClientHttpRequestFactory(http);
        request.setReadTimeout(Duration.ofSeconds(3));
        client = RestClient.builder().baseUrl(url).requestFactory(request).build();
    }

    PaymentPlayerClient(RestClient client) { this.client = client; }

    void requirePlayer(UUID playerId) {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken authentication)
                || !authentication.isAuthenticated())
            throw new AccessDeniedException("A verified account is required to validate an invoice player.");
        UUID academy = TenantContext.currentAcademyId();
        if (TenantContext.SYSTEM.equals(academy) || !academy.toString().equals(authentication.getToken().getClaimAsString("academy_id")))
            throw new AccessDeniedException("A matching verified academy is required to validate an invoice player.");
        try {
            JsonNode player = client.get().uri("/api/v1/players/{id}", playerId)
                    .headers(headers -> headers.setBearerAuth(authentication.getToken().getTokenValue()))
                    .retrieve().body(JsonNode.class);
            if (player == null || !playerId.toString().equals(player.path("id").asText()))
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The player service returned an invalid player response.");
            if (player.has("academyId") && !academy.toString().equals(player.path("academyId").asText()))
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The player service returned an invalid academy response.");
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) throw new NotFoundException("Player not found in this academy.");
            if (ex.getStatusCode().value() == 401 || ex.getStatusCode().value() == 403)
                throw new AccessDeniedException("The invoice player is outside your authorized scope.");
            throw unavailable();
        } catch (RestClientException ex) { throw unavailable(); }
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Player verification is unavailable; the invoice was not created.");
    }
}
