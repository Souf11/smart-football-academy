package com.smartfootball.gateway;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.test.StepVerifier;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.cloud.gateway.server.webflux.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.cloud.gateway.config.GatewayRedisAutoConfiguration",
        "management.health.redis.enabled=false",
        "sfa.cors.allowed-origins=http://localhost:4200"
})
@AutoConfigureWebTestClient
class GatewayConfigurationTest {
    @Autowired WebTestClient client;
    @Autowired GatewayConfiguration configuration;
    @MockitoBean ReactiveJwtDecoder decoder;

    @BeforeEach void absoluteOrigin() {
        client = client.mutate().baseUrl("http://localhost").build();
    }

    private JwtAuthenticationToken token(String academyId) {
        var claims = academyId == null ? Map.<String, Object>of() : Map.<String, Object>of("academy_id", academyId);
        var jwt = Jwt.withTokenValue("token").header("alg", "none").claim("sub", "user-1")
                .claims(current -> current.putAll(claims))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
        return new JwtAuthenticationToken(jwt, List.of());
    }

    @Test void principalKeyResolverUsesAcademyAndNameForAuthenticatedClients() {
        var request = MockServerHttpRequest.get("/api/v1/players")
                .remoteAddress(new InetSocketAddress("127.0.0.1", 5000)).build();
        var exchange = MockServerWebExchange.builder(request).principal(token("academy-42")).build();
        StepVerifier.create(configuration.principalKeyResolver().resolve(exchange))
                .expectNext("academy-42:user-1").verifyComplete();
    }

    @Test void principalKeyResolverFallsBackForAnonymousOrUnscopedClients() {
        var request = MockServerHttpRequest.get("/api/v1/players")
                .remoteAddress(new InetSocketAddress("10.0.0.7", 5000)).build();
        StepVerifier.create(configuration.principalKeyResolver().resolve(MockServerWebExchange.from(request)))
                .expectNext("public:10.0.0.7").verifyComplete();
        StepVerifier.create(configuration.principalKeyResolver().resolve(
                MockServerWebExchange.builder(request).principal(token(null)).build()))
                .expectNext("public:10.0.0.7").verifyComplete();
        StepVerifier.create(configuration.principalKeyResolver().resolve(MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/players").build())))
                .expectNext("public:unknown").verifyComplete();
    }

    @Test void publicConfigAndWebhookRoutesDoNotRequireAuthentication() {
        assertNotEquals(401, client.get().uri("/api/v1/auth/config").exchange()
                .expectBody().returnResult().getStatus().value());
        assertNotEquals(401, client.post()
                .uri("/api/v1/payment-webhooks/youcanpay/11111111-1111-1111-1111-111111111111")
                .exchange().expectBody().returnResult().getStatus().value());
        client.get().uri("/api/v1/payment-webhooks/youcanpay/11111111-1111-1111-1111-111111111111")
                .exchange().expectStatus().isUnauthorized();
    }

    @Test void authenticatedRoutesAndAdminMetricsAreRoleGated() {
        assertNotEquals(401, client.mutateWith(mockJwt().authorities(new SimpleGrantedAuthority("ROLE_COACH")))
                .get().uri("/api/v1/players").exchange().expectBody().returnResult().getStatus().value());
        client.mutateWith(mockJwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                .get().uri("/actuator/prometheus").exchange().expectStatus().isOk();
    }

    @Test void corsPreflightExposesDownloadHeadersWithoutCredentials() {
        client.options().uri("/api/v1/players").header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "PUT")
                .header("Access-Control-Request-Headers", "authorization,content-type,idempotency-key,if-match")
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "http://localhost:4200")
                .expectHeader().doesNotExist("Access-Control-Allow-Credentials")
                .expectHeader().valueEquals("Access-Control-Max-Age", "3600")
                .expectHeader().valueEquals("Access-Control-Expose-Headers", "Location, ETag, Retry-After, Content-Disposition");
    }
}
