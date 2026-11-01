package com.smartfootball.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class IdentityAdminClientTest {
    private HttpServer server;
    private IdentityAdminClient client;
    private final ObjectMapper mapper = new ObjectMapper();
    private final UUID subject = UUID.randomUUID();
    private final UUID team = UUID.randomUUID();
    private final AtomicReference<String> update = new AtomicReference<>();
    private final AtomicReference<String> tokenForm = new AtomicReference<>();
    private final AtomicReference<String> adminAuthorization = new AtomicReference<>();
    private final AtomicInteger requests = new AtomicInteger();
    private int userStatus = 200;
    private int tokenStatus = 200;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            String path = exchange.getRequestURI().getPath();
            byte[] response;
            int status;
            if (path.endsWith("/token")) {
                tokenForm.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                response = "{\"access_token\":\"service-account-token\"}".getBytes(StandardCharsets.UTF_8);
                status = tokenStatus;
            } else {
                adminAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                if ("PUT".equals(exchange.getRequestMethod())) {
                    update.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    response = new byte[0];
                    status = 204;
                } else {
                    String body = "{\"id\":\"" + subject + "\",\"email\":\"private@example.invalid\","
                            + "\"firstName\":\"Private\",\"attributes\":{\"team_ids\":[\"" + team
                            + "\"],\"player_ids\":[],\"preferred-language\":[\"ar\"],\"external-key\":[\"preserve-me\"]}}";
                    response = body.getBytes(StandardCharsets.UTF_8);
                    status = userStatus;
                }
            }
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, status == 204 ? -1 : response.length);
            if (status != 204) exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        client = new IdentityAdminClient(RestClient.builder(), baseUrl(), "smart-football-realm", "private-test-secret");
    }

    @AfterEach
    void stop() { server.stop(0); }

    @Test
    void readsReturnOnlySubjectAndMembershipIdsNeverIdentityPii() throws Exception {
        UserAssignments assignments = client.read(subject);
        JsonNode json = mapper.readTree(mapper.writeValueAsString(assignments));
        assertThat(json.size()).isEqualTo(3);
        assertThat(json.has("email")).isFalse();
        assertThat(json.has("firstName")).isFalse();
        assertThat(assignments.teamIds()).containsExactly(team);
        assertThat(tokenForm.get()).contains("grant_type=client_credentials", "client_id=sfa-identity-admin");
        assertThat(adminAuthorization.get()).isEqualTo("Bearer service-account-token");
    }

    @Test
    void updatesPreserveUnrelatedAttributesAndDoNotSendIdentityFields() throws Exception {
        UUID player = UUID.randomUUID();
        client.replace(subject, new AccessAssignmentsRequest(Set.of(), Set.of(player)));
        JsonNode body = mapper.readTree(update.get());
        assertThat(body.size()).isEqualTo(1);
        assertThat(body.has("attributes")).isTrue();
        assertThat(body.path("attributes").path("preferred-language").get(0).asText()).isEqualTo("ar");
        assertThat(body.path("attributes").path("external-key").get(0).asText()).isEqualTo("preserve-me");
        assertThat(body.path("attributes").path("team_ids")).isEmpty();
        assertThat(body.path("attributes").path("player_ids").get(0).asText()).isEqualTo(player.toString());
        assertThat(update.get()).doesNotContain("email", "firstName", "private-test-secret", "password", "realmRoles");
    }

    @Test
    void absentSecretFailsClosedWithoutAnyHttpCall() {
        IdentityAdminClient unconfigured = new IdentityAdminClient(RestClient.builder(), baseUrl(), "realm", "");
        assertThatThrownBy(() -> unconfigured.read(subject)).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(503));
        assertThat(requests.get()).isZero();
    }

    @Test
    void missingSubjectIs404WithoutLeakingUpstreamResponse() {
        userStatus = 404;
        assertThatThrownBy(() -> client.read(subject)).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> {
                    assertThat(error.getStatusCode().value()).isEqualTo(404);
                    assertThat(error.getReason()).isEqualTo("Identity subject not found");
                });
    }

    @Test
    void rejectedServiceCredentialsReturnSanitized503() {
        tokenStatus = 401;
        assertThatThrownBy(() -> client.read(subject)).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> {
                    assertThat(error.getStatusCode().value()).isEqualTo(503);
                    assertThat(error.getReason()).doesNotContain("secret", "access_token");
                });
    }

    private String baseUrl() { return "http://127.0.0.1:" + server.getAddress().getPort(); }
}
