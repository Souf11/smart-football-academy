package com.smartfootball.training;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/** A single bounded directory read validates foreign IDs; the service never owns player records. */
@Component
class TrainingDirectoryClient {
    private final RestClient client;
    TrainingDirectoryClient(@Value("${sfa.player-service-url:http://localhost:8082}") String baseUrl) {
        var requests=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        requests.setReadTimeout(Duration.ofSeconds(3)); client=RestClient.builder().baseUrl(baseUrl).requestFactory(requests).build();
    }
    void assertTeam(UUID teamId) { read("/api/v1/teams/"+teamId,Object.class); }
    void assertPlayers(UUID teamId,Collection<UUID> players) {
        UUID[] roster=read("/api/v1/players/teams/"+teamId+"/roster-ids",UUID[].class);
        if(roster==null || !new HashSet<>(Arrays.asList(roster)).containsAll(players)) throw new IllegalArgumentException("Every player must belong to the session or match team");
    }
    private <T> T read(String path,Class<T> type) {
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        if(authentication==null || !(authentication.getPrincipal() instanceof Jwt jwt)) throw new AccessDeniedException("A verified account is required");
        try { return client.get().uri(path).headers(h->h.setBearerAuth(jwt.getTokenValue())).retrieve().body(type); }
        catch(RestClientResponseException e) {
            if(e.getStatusCode().value()==403) throw new AccessDeniedException("Player directory access denied");
            if(e.getStatusCode().value()==404) throw new IllegalArgumentException("Team not found");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Player directory is temporarily unavailable");
        } catch(RestClientException e) { throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Player directory is temporarily unavailable"); }
    }
}
