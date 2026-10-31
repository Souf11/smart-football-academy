package com.smartfootball.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        client.requireTeam(id, "verified-token");
        assertThat(bearer.get()).isEqualTo("Bearer verified-token");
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
