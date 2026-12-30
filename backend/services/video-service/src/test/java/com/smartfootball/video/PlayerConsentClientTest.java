package com.smartfootball.video;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;
import java.net.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import static org.assertj.core.api.Assertions.*;

class PlayerConsentClientTest {
    private final UUID team = UUID.randomUUID();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer upstream;
    private PlayerConsentClient client;
    @BeforeEach void setup() throws Exception {
        upstream = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0); upstream.start();
        client = new PlayerConsentClient("http://localhost:" + upstream.getAddress().getPort());
        Jwt token = Jwt.withTokenValue("caller-token").header("alg", "RS256").subject("staff").claim("team_ids", List.of(team.toString())).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority("ROLE_COACH"))));
    }
    @AfterEach void clear() { upstream.stop(0); SecurityContextHolder.clearContext(); }
    /** A real HTTP exchange, so message conversion and the bearer token are exercised as in production. */
    private void respond(int status, String json) {
        upstream.createContext("/", exchange -> {
            requests.add(exchange.getRequestURI() + " " + exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length); exchange.getResponseBody().write(body); exchange.close();
        });
    }
    private String decision(boolean allowed, int players) {
        return "{\"teamId\":\"" + team + "\",\"allowed\":" + allowed + ",\"playerCount\":" + players + ",\"missingConsentPlayerIds\":[]}";
    }
    @Test void completeTeamConsentAllowsFilming() {
        respond(200, decision(true, 16));
        assertThatCode(() -> client.requireConsent(team)).doesNotThrowAnyException();
        assertThat(requests).containsExactly("/api/v1/players/teams/" + team + "/video-consent Bearer caller-token");
    }
    @Test void oneMissingConsentBlocksTheTeam() {
        respond(200, decision(false, 16)); assertStatus(() -> client.requireConsent(team), HttpStatus.FORBIDDEN);
    }
    @Test void aTeamWithoutPlayersCannotBeFilmed() {
        respond(200, decision(true, 0)); assertStatus(() -> client.requireConsent(team), HttpStatus.FORBIDDEN);
    }
    @Test void consentIsNeverAssumedWhenItCannotBeChecked() {
        respond(500, "{}"); assertStatus(() -> client.requireConsent(team), HttpStatus.SERVICE_UNAVAILABLE);
        SecurityContextHolder.clearContext(); assertStatus(() -> client.requireConsent(team), HttpStatus.FORBIDDEN);
    }
    private static void assertStatus(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, HttpStatus status) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(status));
    }
}
