package com.smartfootball.gateway;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.web.reactive.server.WebTestClient;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.cloud.gateway.server.webflux.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.cloud.gateway.config.GatewayRedisAutoConfiguration",
        "management.health.redis.enabled=false",
        "sfa.cors.allowed-origins=http://localhost:4200"
})
@AutoConfigureWebTestClient
class GatewaySecurityTest {
    @Autowired WebTestClient client;
    @MockitoBean ReactiveJwtDecoder decoder;
    @BeforeEach void giveMockRequestsAnAbsoluteOrigin() {
        client = client.mutate().baseUrl("http://localhost").build();
    }
    @Test void businessRoutesRequireAuthentication() {
        client.get().uri("/api/v1/players").exchange().expectStatus().isUnauthorized();
    }
    @Test void healthIsPublicAndManagementMetricsRequireAdministratorRole() {
        client.get().uri("/actuator/health/liveness").exchange().expectStatus().isOk();
        client.mutateWith(mockJwt().authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_COACH")))
                .get().uri("/actuator/prometheus").exchange().expectStatus().isForbidden();
    }
    @Test void browserPreflightAllowsConfiguredOriginAndRejectsUnknownOrigin() {
        client.options().uri("/api/v1/players").header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "authorization,content-type")
                .exchange().expectStatus().isOk().expectHeader().valueEquals("Access-Control-Allow-Origin", "http://localhost:4200");
        client.options().uri("/api/v1/players").header("Origin", "https://untrusted.example")
                .header("Access-Control-Request-Method", "GET").exchange().expectStatus().isForbidden();
    }
}
