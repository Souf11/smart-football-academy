package com.smartfootball.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayHttpTest {
    private static final List<HttpServer> DOWNSTREAMS = new ArrayList<>();
    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort int port;
    private WebTestClient client;
    @MockitoBean ReactiveJwtDecoder decoder;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry properties) throws IOException {
        for (String service : List.of("academy", "player", "training", "video", "analytics", "notification", "medical", "payment")) {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                byte[] response = JSON.writeValueAsBytes(Map.of(
                        "service", service,
                        "path", exchange.getRequestURI().getRawPath(),
                        "query", exchange.getRequestURI().getRawQuery() == null ? "" : exchange.getRequestURI().getRawQuery(),
                        "authorization", exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION) == null
                                ? "" : exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION)));
                exchange.getResponseHeaders().set(HttpHeaders.CONTENT_TYPE, "application/json");
                exchange.sendResponseHeaders(200, response.length);
                try (var body = exchange.getResponseBody()) { body.write(response); }
            });
            server.start();
            DOWNSTREAMS.add(server);
            String address = "http://127.0.0.1:" + server.getAddress().getPort();
            properties.add("services." + service, () -> address);
        }
        properties.add("app.cors.allowed-origins", () -> "http://localhost:4200,http://localhost:8100");
    }

    @BeforeEach
    void tokens() {
        client = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port)
                .responseTimeout(Duration.ofSeconds(10)).build();
        when(decoder.decode("valid-coach")).thenReturn(Mono.just(token("valid-coach", "COACH")));
        when(decoder.decode("valid-admin")).thenReturn(Mono.just(token("valid-admin", "ADMIN")));
        when(decoder.decode("invalid")).thenReturn(Mono.error(new BadJwtException("Invalid signature")));
    }

    @AfterAll
    static void closeDownstreams() { DOWNSTREAMS.forEach(server -> server.stop(0)); }

    @Test
    void unauthenticatedApiRequestIsRejectedBeforeForwarding() {
        client.get().uri("/api/v1/players").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueMatches(HttpHeaders.WWW_AUTHENTICATE, "Bearer.*")
                .expectHeader().doesNotExist(HttpHeaders.SET_COOKIE);
    }

    @Test
    void invalidBearerIsRejected() {
        client.get().uri("/api/v1/teams")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid").exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void healthIsAvailableWithoutToken() {
        client.get().uri("/actuator/health").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    void managementDetailsRequireAdminRoleFromRealmClaims() {
        client.get().uri("/actuator/info").header(HttpHeaders.AUTHORIZATION, "Bearer valid-coach")
                .exchange().expectStatus().isForbidden();
        client.get().uri("/actuator/info").header(HttpHeaders.AUTHORIZATION, "Bearer valid-admin")
                .exchange().expectStatus().isOk();
    }

    @ParameterizedTest
    @CsvSource({
        "/api/v1/academies,academy", "/api/v1/academies/example,academy",
        "/api/v1/teams,academy", "/api/v1/teams/example,academy",
        "/api/v1/players,player", "/api/v1/players/example,player",
        "/api/v1/training-sessions,training", "/api/v1/training-sessions/example,training",
        "/api/v1/matches,training", "/api/v1/matches/example,training",
        "/api/v1/videos,video", "/api/v1/videos/example,video",
        "/api/v1/analytics,analytics", "/api/v1/analytics/team/example,analytics",
        "/api/v1/notifications,notification", "/api/v1/notifications/example,notification",
        "/api/v1/access/me,academy", "/api/v1/access/users/example/assignments,academy",
        "/api/v1/medical-records,medical", "/api/v1/medical-records/example,medical",
        "/api/v1/payments,payment", "/api/v1/payments/example,payment"
    })
    void forwardsToCorrectServiceWithoutChangingPathQueryOrBearer(String path, String service) {
        client.get().uri(path + "?page=2&size=5")
                .header(HttpHeaders.AUTHORIZATION, "Bearer valid-coach").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.service").isEqualTo(service)
                .jsonPath("$.path").isEqualTo(path)
                .jsonPath("$.query").isEqualTo("page=2&size=5")
                .jsonPath("$.authorization").isEqualTo("Bearer valid-coach");
    }

    @Test
    void unmappedApiPathDoesNotFallThroughToAnyService() {
        client.get().uri("/api/v1/unmapped")
                .header(HttpHeaders.AUTHORIZATION, "Bearer valid-coach")
                .exchange().expectStatus().isNotFound();
    }

    @Test
    void approvedFrontendMayPreflightBearerRequestsWithoutToken() {
        client.options().uri("/api/v1/players")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type")
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200")
                .expectHeader().valueMatches(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, ".*POST.*");
    }

    @Test
    void unapprovedOriginCannotPreflightBearerRequests() {
        client.options().uri("/api/v1/players")
                .header(HttpHeaders.ORIGIN, "https://untrusted.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange().expectStatus().isForbidden()
                .expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    private static Jwt token(String value, String role) {
        return Jwt.withTokenValue(value).header("alg", "RS256").subject("test-user")
                .issuedAt(Instant.now().minusSeconds(1)).expiresAt(Instant.now().plusSeconds(60))
                .claim("realm_access", Map.of("roles", List.of(role))).build();
    }
}
