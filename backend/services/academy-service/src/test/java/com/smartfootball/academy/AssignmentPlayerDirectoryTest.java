package com.smartfootball.academy;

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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class AssignmentPlayerDirectoryTest {
    private HttpServer server;
    private AssignmentPlayerDirectory client;
    private final UUID player = UUID.randomUUID();
    private final UUID team = UUID.randomUUID();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private int status = 200;
    private String body;

    @BeforeEach
    void setUp() throws Exception {
        body = "{\"id\":\"" + player + "\",\"teamId\":\"" + team
                + "\",\"archived\":false,\"firstName\":\"Private\",\"dateOfBirth\":\"2010-01-01\"}";
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] response = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        client = new AssignmentPlayerDirectory(RestClient.builder(),
                "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stop() { server.stop(0); }

    @Test
    void verifiesPlayerReferenceUsingForwardedCallerTokenAndDiscardsPii() {
        var result = client.player(player, jwt());
        assertThat(result.id()).isEqualTo(player);
        assertThat(result.teamId()).isEqualTo(team);
        assertThat(result.archived()).isFalse();
        assertThat(authorization.get()).isEqualTo("Bearer caller-jwt");
    }

    @Test
    void missingPlayerReturns400() {
        status = 404;
        assertThatThrownBy(() -> client.player(player, jwt())).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(400));
    }

    @Test
    void malformedReferenceDoesNotGrantAssignment() {
        body = "{\"id\":\"" + player + "\",\"teamId\":\"" + team + "\"}";
        assertThatThrownBy(() -> client.player(player, jwt())).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(503));
    }

    @Test
    void upstreamFailureIsSanitized503() {
        status = 500;
        body = "{\"password\":\"not-to-be-returned\"}";
        assertThatThrownBy(() -> client.player(player, jwt())).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> {
                    assertThat(error.getStatusCode().value()).isEqualTo(503);
                    assertThat(error.getReason()).doesNotContain("password");
                });
    }

    private Jwt jwt() {
        return Jwt.withTokenValue("caller-jwt").header("alg", "RS256").subject("admin").build();
    }
}
