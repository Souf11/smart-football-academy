package com.smartfootball.common.security;

import com.smartfootball.common.tenant.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantAuthenticationFilterTest {
    final TenantOperations tenants = mock(TenantOperations.class);
    final UUID academy = UUID.randomUUID();
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private void authenticate(String role, Map<String, Object> claims) {
        var builder = Jwt.withTokenValue("test").header("alg", "RS256").subject("test-account").claim("realm_access", Map.of("roles", List.of(role)));
        claims.forEach(builder::claim); Jwt jwt = builder.build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, new KeycloakRolesConverter().convert(jwt)));
    }
    @Test void staffWithoutMfaAndClientsWithoutTenantAreRejected() throws Exception {
        var filter = new TenantAuthenticationFilter(tenants, true);
        authenticate("COACH", Map.of("academy_id", academy.toString(), "acr", "1"));
        var response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/players"), response, (req, res) -> fail("Must reject password-only staff."));
        assertThat(response.getStatus()).isEqualTo(403);
        authenticate("PARENT", Map.of()); response = new MockHttpServletResponse();
        var request = new MockHttpServletRequest("GET", "/api/v1/players"); request.addHeader("X-Academy-Id", academy.toString());
        filter.doFilter(request, response, (req, res) -> fail("Headers cannot create an academy claim."));
        assertThat(response.getStatus()).isEqualTo(403); verifyNoInteractions(tenants);
    }
    @Test void verifiedStaffGetsScopedContextWhichIsClearedAfterRequest() throws Exception {
        authenticate("COACH", Map.of("academy_id", academy.toString(), "acr", "2"));
        new TenantAuthenticationFilter(tenants, true).doFilter(new MockHttpServletRequest("GET", "/api/v1/players"), new MockHttpServletResponse(),
                (req, res) -> assertThat(TenantContext.requireAcademyId()).isEqualTo(academy));
        assertThat(TenantContext.currentAcademyId()).isEqualTo(TenantContext.SYSTEM); verify(tenants).register(academy);
    }
    @Test void anUnverifiedInvitationPathCannotRegisterAnAcademy() throws Exception {
        authenticate("PARENT", Map.of());
        String path = "/api/v1/invitations/" + academy + "/" + "x".repeat(43) + "/accept";
        new TenantAuthenticationFilter(tenants, true).doFilter(new MockHttpServletRequest("POST", path), new MockHttpServletResponse(),
                (req, res) -> assertThat(TenantContext.requireAcademyId()).isEqualTo(academy));
        verifyNoInteractions(tenants); assertThat(TenantContext.currentAcademyId()).isEqualTo(TenantContext.SYSTEM);
    }
    @Test void publicConfigurationRemainsAvailableWithAnUnassignedVerifiedToken() throws Exception {
        authenticate("PARENT", Map.of());
        var response = new MockHttpServletResponse();
        new TenantAuthenticationFilter(tenants, true).doFilter(new MockHttpServletRequest("GET", "/api/v1/auth/config"), response,
                (req, res) -> ((jakarta.servlet.http.HttpServletResponse)res).setStatus(200));
        assertThat(response.getStatus()).isEqualTo(200);
        verifyNoInteractions(tenants); assertThat(TenantContext.currentAcademyId()).isEqualTo(TenantContext.SYSTEM);
    }
}
