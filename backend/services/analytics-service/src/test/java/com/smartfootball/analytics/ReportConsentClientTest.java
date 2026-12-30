package com.smartfootball.analytics;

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

class ReportConsentClientTest {
    private final UUID player = UUID.randomUUID(), team = UUID.randomUUID();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer upstream;
    private ReportConsentClient client;
    @BeforeEach void setup() throws Exception {
        upstream = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0); upstream.start();
        client = new ReportConsentClient("http://localhost:" + upstream.getAddress().getPort());
        Jwt token = Jwt.withTokenValue("caller-token").header("alg", "RS256").subject("staff").claim("team_ids", List.of(team.toString())).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority("ROLE_PARENT"))));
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
    private String consent(String purpose, boolean granted) {
        return "{\"playerId\":\"" + player + "\",\"purpose\":\"" + purpose + "\",\"granted\":" + granted + "}";
    }
    private String history(String... newestFirst) { return "{\"content\":[" + String.join(",", newestFirst) + "]}"; }
    @Test void bothConsentsAreNeeded() {
        respond(200, history(consent("VIDEO_CAPTURE", true), consent("AI_ANALYSIS", true)));
        assertThat(client.allowed(player)).isTrue();
        assertThat(requests).singleElement().asString().startsWith("/api/v1/players/" + player + "/consents?").endsWith("Bearer caller-token");
        upstream.removeContext("/"); respond(200, history(consent("VIDEO_CAPTURE", true)));
        assertThat(client.allowed(player)).isFalse();
    }
    @Test void aLaterWithdrawalOverridesAnEarlierConsent() {
        respond(200, history(consent("AI_ANALYSIS", false), consent("VIDEO_CAPTURE", true), consent("AI_ANALYSIS", true)));
        assertThat(client.allowed(player)).isFalse();
    }
    @Test void consentIsNeverAssumedWhenItCannotBeChecked() {
        respond(200, "{}"); assertThat(client.allowed(player)).isFalse();
        upstream.removeContext("/"); respond(500, "{}"); assertThat(client.allowed(player)).isFalse();
        SecurityContextHolder.clearContext(); assertThat(client.allowed(player)).isFalse();
    }
    @Test void identifiedPlayerMustBelongToTheTeam() {
        respond(200, "{\"id\":\"" + player + "\",\"teamId\":\"" + team + "\"}");
        assertThatCode(() -> client.requireTeamMembership(player, team)).doesNotThrowAnyException();
        UUID other = UUID.randomUUID();
        assertStatus(() -> client.requireTeamMembership(player, other), HttpStatus.BAD_REQUEST);
    }
    @Test void membershipCheckFailsClosed() {
        respond(500, "{}"); assertStatus(() -> client.requireTeamMembership(player, team), HttpStatus.SERVICE_UNAVAILABLE);
        SecurityContextHolder.clearContext(); assertStatus(() -> client.requireTeamMembership(player, team), HttpStatus.FORBIDDEN);
    }
    private static void assertStatus(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, HttpStatus status) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(status));
    }
}
