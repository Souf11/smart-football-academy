package com.smartfootball.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class TeamClientTest {
    private HttpServer server;
    private TeamClient client;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        client = new TeamClient(RestClient.builder(), "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stopServer() { server.stop(0); }

    @Test
    void forwardsBearerAndChecksRequestedTeam() {
        UUID id = UUID.randomUUID();
        AtomicReference<String> bearer = new AtomicReference<>();
        server.createContext("/api/v1/teams/" + id, exchange -> {
            bearer.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = ("{\"id\":\"" + id + "\",\"archived\":false}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        client.requireTeam(id, "verified-token");
        assertThat(bearer.get()).isEqualTo("Bearer verified-token");
    }

    @Test
    void archivedTeamRejectsNewPlayersButPreservesExistingProfileUpdates() {
        UUID id = UUID.randomUUID();
        respond(200, "{\"id\":\"" + id + "\",\"archived\":true}");
        assertThatThrownBy(() -> client.requireActiveTeam(id, "token"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
        client.requireExistingTeam(id, "token");
    }

    @ParameterizedTest
    @ValueSource(ints = {301, 302, 307, 308})
    void redirectsAreNeverAcceptedAsValidTeamReferences(int status) {
        respond(status, "{}");
        assertStatus(503);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "not-json", "[]", "{\"id\":null,\"archived\":false}",
            "{\"id\":\"00000000-0000-0000-0000-000000000001\",\"archived\":false}"})
    void emptyMalformedAndMismatchedReferencesFailClosed(String body) {
        respond(200, body);
        assertStatus(503);
    }

    @Test
    void absentArchiveFlagIsAnInvalidReference() {
        UUID id = UUID.randomUUID();
        respond(200, "{\"id\":\"" + id + "\"}");
        assertThatThrownBy(() -> client.requireExistingTeam(id, "token"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"false\"", "0", "null", "{}", "[]"})
    void archiveFlagMustBeAnExplicitJsonBoolean(String archiveValue) {
        UUID id = UUID.randomUUID();
        respond(200, "{\"id\":\"" + id + "\",\"archived\":" + archiveValue + "}");
        assertThatThrownBy(() -> client.requireExistingTeam(id, "token"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    }

    private void respond(int status, String json) {
        server.createContext("/api/v1/teams/", exchange -> {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
    }

    @Test
    void missingTeamIsAnInvalidReference() {
        server.createContext("/api/v1/teams/", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        assertStatus(422);
    }

    @Test
    void downstreamDenialIsPreserved() {
        server.createContext("/api/v1/teams/", exchange -> {
            exchange.sendResponseHeaders(403, -1);
            exchange.close();
        });
        assertStatus(403);
    }

    @Test
    void downstreamFailureDoesNotAcceptUnverifiedReferences() {
        server.createContext("/api/v1/teams/", exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        assertStatus(503);
    }

    private void assertStatus(int status) {
        assertThatThrownBy(() -> client.requireTeam(UUID.randomUUID(), "token"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode().value()).isEqualTo(status));
    }
}
