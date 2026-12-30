package com.smartfootball.identity;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.smartfootball.common.tenant.TenantContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakMembershipProvisionerTest {
    @Test void membershipUpdatePreservesTheVerifiedProfile() throws IOException {
        String users = "/admin/realms/academy/users/subject";
        UUID academy = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        var persistedProfile = new AtomicReference<JsonNode>();
        var mapper = new ObjectMapper();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/realms/academy/protocol/openid-connect/token", exchange ->
                respond(exchange, 200, "{\"access_token\":\"service-token\"}"));
        server.createContext("/admin/realms/academy/roles/PARENT", exchange ->
                respond(exchange, 200, "{\"name\":\"PARENT\"}"));
        server.createContext(users + "/logout", exchange -> respond(exchange, 204, ""));
        server.createContext(users + "/role-mappings/realm", exchange -> respond(exchange, 204, ""));
        server.createContext(users, exchange -> {
            if (exchange.getRequestMethod().equals("PUT")) {
                persistedProfile.set(mapper.readTree(exchange.getRequestBody()));
                respond(exchange, 204, "");
            } else {
                respond(exchange, 200, """
                        {"username":"parent","email":"parent@example.test","emailVerified":true,
                         "firstName":"Test","lastName":"Parent","attributes":{"phone_number":["+212600000010"]}}
                        """);
            }
        });
        server.start();
        try {
            var provisioner = new KeycloakMembershipProvisioner("http://127.0.0.1:" + server.getAddress().getPort(),
                    "academy", "sfa-provisioner", "test-secret");
            TenantContext.runAs(academy, () -> provisioner.assign("subject", "parent@example.test", "PARENT", List.of(), List.of(player)));

            JsonNode profile = persistedProfile.get();
            assertThat(profile.path("username").asString("")).isEqualTo("parent");
            assertThat(profile.path("email").asString("")).isEqualTo("parent@example.test");
            assertThat(profile.path("emailVerified").asBoolean()).isTrue();
            assertThat(profile.path("firstName").asString("")).isEqualTo("Test");
            assertThat(profile.path("lastName").asString("")).isEqualTo("Parent");
            assertThat(profile.at("/attributes/academy_id/0").asString("")).isEqualTo(academy.toString());
            assertThat(profile.at("/attributes/player_ids/0").asString("")).isEqualTo(player.toString());
            assertThat(profile.at("/attributes/phone_number/0").asString("")).isEqualTo("+212600000010");
        } finally {
            server.stop(0);
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        try (exchange) {
            if (status == 204) {
                exchange.sendResponseHeaders(status, -1);
                return;
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }
}
