package com.smartfootball.payment;

import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.tenant.TenantContext;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import java.net.SocketTimeoutException;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class PaymentPlayerClientTest {
    final UUID academy = UUID.randomUUID(), player = UUID.randomUUID();
    RestClient.Builder builder;
    MockRestServiceServer upstream;
    PaymentPlayerClient client;
    @BeforeEach void setup() {
        builder = RestClient.builder().baseUrl("http://academy.test");
        upstream = MockRestServiceServer.bindTo(builder).build();
        client = new PaymentPlayerClient(builder.build());
        authenticate(academy);
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    void authenticate(UUID tenant) {
        Jwt token = Jwt.withTokenValue("verified-payment-test-token").header("alg", "RS256").subject("billing-admin")
                .claim("academy_id", tenant.toString()).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }
    String playerUrl() { return "http://academy.test/api/v1/players/" + player; }
    void validate() { TenantContext.runAs(academy, () -> client.requirePlayer(player)); }

    @Test void resolvesExactPlayerThroughAuthorizedApiWithTheCallersBearerToken() {
        upstream.expect(requestTo(playerUrl())).andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer verified-payment-test-token"))
                .andRespond(withSuccess("{\"id\":\"" + player + "\",\"enrollmentStatus\":\"PENDING\"}", MediaType.APPLICATION_JSON));
        assertThatCode(this::validate).doesNotThrowAnyException(); upstream.verify();
    }
    @Test void missingAndForeignAcademyPlayersRemainNotFound() {
        // The authoritative player service applies the forwarded token's tenant policy before lookup.
        upstream.expect(requestTo(playerUrl())).andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer verified-payment-test-token"))
                .andRespond(withResourceNotFound());
        assertThatThrownBy(this::validate).isInstanceOf(NotFoundException.class).hasMessage("Player not found in this academy.");
        upstream.verify();
    }
    @Test void inaccessiblePlayerResponseDoesNotBecomeAnAcceptedInvoiceReference() {
        upstream.expect(requestTo(playerUrl())).andRespond(withStatus(HttpStatus.FORBIDDEN));
        assertThatThrownBy(this::validate).isInstanceOf(AccessDeniedException.class); upstream.verify();
    }
    @Test void upstreamFailureIsReportedAsUnavailable() {
        upstream.expect(requestTo(playerUrl())).andRespond(withServerError());
        assertStatus(HttpStatus.SERVICE_UNAVAILABLE); upstream.verify();
    }
    @Test void upstreamReadTimeoutIsReportedAsUnavailable() {
        upstream.expect(requestTo(playerUrl())).andRespond(withException(new SocketTimeoutException("synthetic upstream timeout")));
        assertStatus(HttpStatus.SERVICE_UNAVAILABLE); upstream.verify();
    }
    @Test void wrongPlayerResponseIsRejectedInsteadOfBillingAnotherPlayer() {
        upstream.expect(requestTo(playerUrl())).andRespond(withSuccess("{\"id\":\"" + UUID.randomUUID() + "\"}", MediaType.APPLICATION_JSON));
        assertStatus(HttpStatus.BAD_GATEWAY); upstream.verify();
    }
    @Test void explicitForeignAcademyResponseIsRejectedEvenWithMatchingPlayerId() {
        upstream.expect(requestTo(playerUrl())).andRespond(withSuccess("{\"id\":\"" + player + "\",\"academyId\":\"" + UUID.randomUUID() + "\"}", MediaType.APPLICATION_JSON));
        assertStatus(HttpStatus.BAD_GATEWAY); upstream.verify();
    }
    @Test void anonymousOrMismatchedTenantContextCannotQueryThePlayerDirectory() {
        SecurityContextHolder.clearContext();
        assertThatThrownBy(this::validate).isInstanceOf(AccessDeniedException.class);
        authenticate(UUID.randomUUID());
        assertThatThrownBy(this::validate).isInstanceOf(AccessDeniedException.class);
        authenticate(academy);
        assertThatThrownBy(() -> client.requirePlayer(player)).isInstanceOf(AccessDeniedException.class);
        upstream.verify();
    }
    void assertStatus(HttpStatus status) {
        assertThatThrownBy(this::validate).isInstanceOfSatisfying(ResponseStatusException.class,
                exception -> assertThat(exception.getStatusCode()).isEqualTo(status));
    }
}
