package com.smartfootball.common.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class AccessControlTest {
    private final AccessControl access = new AccessControl();
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private void authenticate(String role, Map<String, Object> claims) {
        var builder = Jwt.withTokenValue("synthetic-test-token").header("alg", "RS256").subject("account-1")
                .claim("realm_access", Map.of("roles", List.of(role, "UNTRUSTED_ROLE")));
        claims.forEach(builder::claim);
        var jwt = builder.build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, new KeycloakRolesConverter().convert(jwt)));
    }
    @Test void parentCanAccessOnlyLinkedChildren() {
        UUID child = UUID.randomUUID();
        authenticate("PARENT", Map.of("player_ids", List.of(child.toString())));
        assertThat(access.isFamilyOf(child)).isTrue();
        assertThat(access.canAccessPlayer(UUID.randomUUID())).isFalse();
        assertThat(access.isStaff()).isFalse();
    }
    @Test void coachMustHaveAnExplicitTeamAssignment() {
        UUID team = UUID.randomUUID();
        authenticate("COACH", Map.of("team_ids", List.of(team.toString())));
        assertThat(access.canAccessTeam(team)).isTrue();
        assertThat(access.canAccessTeam(UUID.randomUUID())).isFalse();
        assertThat(access.canAccessPlayer(UUID.randomUUID())).isFalse();
    }
    @Test void administrationDoesNotImplyFamilyOrMedicalEntitlement() {
        authenticate("ADMIN", Map.of());
        assertThat(access.isAdmin()).isTrue();
        assertThat(access.isFamilyOf(UUID.randomUUID())).isFalse();
        assertThat(access.hasRole("MEDICAL")).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities())
                .extracting("authority").doesNotContain("ROLE_UNTRUSTED_ROLE");
    }
}
