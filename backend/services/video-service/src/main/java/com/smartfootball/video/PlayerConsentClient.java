package com.smartfootball.video;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Component
class PlayerConsentClient {
    private final RestClient client;
    PlayerConsentClient(@Value("${sfa.player-service-url:http://localhost:8091}") String baseUrl) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var factory = new JdkClientHttpRequestFactory(http); factory.setReadTimeout(Duration.ofSeconds(3));
        this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }
    void requireConsent(UUID teamId) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt))
            throw new ResponseStatusException(FORBIDDEN, "A user JWT is required to verify parental consent");
        try {
            ConsentDecision decision = client.get().uri("/api/v1/players/teams/{teamId}/video-consent", teamId)
                    .headers(h -> h.setBearerAuth(jwt.getToken().getTokenValue())).retrieve().body(ConsentDecision.class);
            if (decision == null || !decision.allowed() || decision.playerCount() < 1)
                throw new ResponseStatusException(FORBIDDEN, "Current video capture and AI consent is required for every player");
        } catch (ResponseStatusException ex) { throw ex; }
        catch (Exception ex) { throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Unable to verify player consent", ex); }
    }
    private record ConsentDecision(UUID teamId, boolean allowed, int playerCount) {}
}
