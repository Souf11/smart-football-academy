package com.smartfootball.training;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;
import java.net.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import static org.assertj.core.api.Assertions.*;

class TrainingDirectoryClientTest {
    private final UUID player = UUID.randomUUID(), team = UUID.randomUUID();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer upstream;
    private TrainingDirectoryClient client;
    @BeforeEach void setup() throws Exception {
        upstream = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0); upstream.start();
        client = new TrainingDirectoryClient("http://localhost:" + upstream.getAddress().getPort());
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
    @Test void acceptsOnlyPlayersOfTheTeamRoster() {
        respond(200, "[\"" + player + "\",\"" + UUID.randomUUID() + "\"]");
        assertThatCode(() -> client.assertPlayers(team, List.of(player))).doesNotThrowAnyException();
        var stranger = List.of(player, UUID.randomUUID());
        assertThatThrownBy(() -> client.assertPlayers(team, stranger)).isInstanceOf(IllegalArgumentException.class);
        assertThat(requests).first().isEqualTo("/api/v1/players/teams/" + team + "/roster-ids Bearer caller-token");
    }
    @Test void knownTeamIsAccepted() {
        respond(200, "{\"id\":\"" + team + "\"}");
        assertThatCode(() -> client.assertTeam(team)).doesNotThrowAnyException();
    }
    @Test void unknownTeamIsABadRequest() {
        respond(404, "{}");
        assertThatThrownBy(() -> client.assertTeam(team)).isInstanceOf(IllegalArgumentException.class).hasMessage("Team not found");
    }
    @Test void refusedTeamIsForbidden() {
        respond(403, "{}");
        assertThatThrownBy(() -> client.assertTeam(team)).isInstanceOf(AccessDeniedException.class);
    }
    @Test void directoryFailuresAreReportedAsUnavailable() {
        respond(500, "{}"); assertStatus(() -> client.assertTeam(team), HttpStatus.SERVICE_UNAVAILABLE);
        upstream.stop(0); assertStatus(() -> client.assertTeam(team), HttpStatus.SERVICE_UNAVAILABLE);
    }
    @Test void anonymousCallersNeverReachTheDirectory() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> client.assertTeam(team)).isInstanceOf(AccessDeniedException.class);
        assertThat(requests).isEmpty();
    }
    private static void assertStatus(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, HttpStatus status) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(status));
    }
}
