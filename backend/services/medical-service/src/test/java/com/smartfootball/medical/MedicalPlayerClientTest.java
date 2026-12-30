package com.smartfootball.medical;

import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.security.AccessControl;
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

class MedicalPlayerClientTest {
    private final UUID player = UUID.randomUUID(), team = UUID.randomUUID();
    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer upstream;
    private MedicalPlayerClient client;
    @BeforeEach void setup() throws Exception {
        upstream = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0); upstream.start();
        client = new MedicalPlayerClient("http://localhost:" + upstream.getAddress().getPort());
        Jwt token = Jwt.withTokenValue("caller-token").header("alg", "RS256").subject("staff").claim("team_ids", List.of(team.toString())).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority("ROLE_MEDICAL"))));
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
    @Test void readsThePlayersTeamWithTheCallersToken() {
        respond(200, "{\"id\":\"" + player + "\",\"teamId\":\"" + team + "\"}");
        assertThat(client.teamOf(player)).isEqualTo(team);
        assertThat(requests).containsExactly("/api/v1/players/" + player + " Bearer caller-token");
    }
    @Test void aPlayerWithoutATeamHasNoTeam() {
        respond(200, "{\"id\":\"" + player + "\",\"teamId\":null}");
        assertThat(client.teamOf(player)).isNull();
        assertThat(client.hasAccessibleTeam(player, new AccessControl())).isFalse();
    }
    @Test void anyAssignedTeamGivesAccess() {
        respond(200, "{\"id\":\"" + player + "\",\"teamIds\":[\"" + UUID.randomUUID() + "\",\"" + team + "\"]}");
        assertThat(client.hasAccessibleTeam(player, new AccessControl())).isTrue();
    }
    @Test void missingPlayerIsNotFound() {
        respond(404, "{}");
        assertThatThrownBy(() -> client.teamOf(player)).isInstanceOf(NotFoundException.class);
    }
    @Test void refusedPlayerIsForbidden() {
        respond(403, "{}");
        assertThatThrownBy(() -> client.teamOf(player)).isInstanceOf(AccessDeniedException.class);
    }
    @Test void failuresAndInvalidAnswersAreNotTreatedAsPlayers() {
        respond(200, "{}"); assertStatus(() -> client.teamOf(player), HttpStatus.BAD_GATEWAY);
        upstream.removeContext("/"); respond(500, "{}"); assertStatus(() -> client.teamOf(player), HttpStatus.SERVICE_UNAVAILABLE);
        upstream.stop(0); assertStatus(() -> client.teamOf(player), HttpStatus.SERVICE_UNAVAILABLE);
    }
    @Test void anonymousCallersNeverReachThePlayerService() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> client.teamOf(player)).isInstanceOf(AccessDeniedException.class);
        assertThat(requests).isEmpty();
    }
    private static void assertStatus(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, HttpStatus status) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(status));
    }
}
