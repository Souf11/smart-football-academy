package com.smartfootball.common.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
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
        UUID child = UUID.fromString("d2ba2ae3-ce44-47d5-95e1-2861eb9dec7b");
        UUID otherChild = UUID.randomUUID();
        authenticate("PARENT", Map.of("player_ids", List.of(child.toString().toUpperCase(Locale.ROOT), "1-1-1-1-1"),
                "player_id", otherChild.toString()));
        assertThat(access.isFamilyOf(child)).isTrue();
        assertThat(access.isFamilyOf(otherChild)).isTrue();
        assertThat(access.isFamilyOf(UUID.fromString("00000001-0001-0001-0001-000000000001"))).isFalse();
        assertThat(access.canAccessPlayer(UUID.randomUUID())).isFalse();
        assertThat(access.isStaff()).isFalse();
    }
    @Test void coachMustHaveAnExplicitTeamAssignment() {
        UUID team = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        authenticate("COACH", Map.of("team_ids", List.of(team.toString().toUpperCase(Locale.ROOT), "legacy-team"),
                "player_id", player.toString()));
        assertThat(access.assignedTeamIds()).containsExactly(team);
        assertThat(access.canAccessTeam(team)).isTrue();
        assertThat(access.canAccessTeam(UUID.randomUUID())).isFalse();
        assertThat(access.canAccessPlayer(player)).isFalse();
    }
    @Test void administrationDoesNotImplyFamilyOrMedicalEntitlement() {
        authenticate("ADMIN", Map.of());
        assertThat(access.isAdmin()).isTrue();
        assertThat(access.isFamilyOf(UUID.randomUUID())).isFalse();
        assertThat(access.hasRole("MEDICAL")).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities())
                .extracting("authority").doesNotContain("ROLE_UNTRUSTED_ROLE");
    }
    @Test void subjectRequiresAVerifiedJwtPrincipal() {
        authenticate("COACH", Map.of());
        assertThat(access.subject()).isEqualTo("account-1");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("local-user", "n/a", List.of()));
        assertThatThrownBy(access::subject).isInstanceOf(AccessDeniedException.class)
                .hasMessage("A verified account is required.");
        SecurityContextHolder.clearContext();
        assertThatThrownBy(access::subject).isInstanceOf(AccessDeniedException.class);
    }
    @Test void staffRolesAndElevatedTenantEntitlements() {
        UUID team = UUID.randomUUID(), player = UUID.randomUUID();
        for (String role : List.of("ADMIN", "TECHNICAL_DIRECTOR")) {
            authenticate(role, Map.of());
            assertThat(access.isStaff()).isTrue();
            assertThat(access.canAccessTeam(team)).isTrue();
            assertThat(access.canAccessPlayer(player)).isTrue();
        }
        authenticate("MEDICAL", Map.of());
        assertThat(access.isStaff()).isTrue();
        assertThat(access.isAdmin()).isFalse();
        assertThat(access.canAccessPlayer(player)).isTrue();
        assertThat(access.canAccessTeam(team)).isFalse();
        authenticate("ANALYST", Map.of());
        assertThat(access.isStaff()).isTrue();
        assertThat(access.hasAnyRole("COACH", "ANALYST")).isTrue();
        assertThat(access.hasAnyRole("COACH", "MEDICAL")).isFalse();
        assertThat(access.canAccessTeam(null)).isFalse();
        assertThat(access.canAccessPlayer(null)).isFalse();
        assertThat(access.isFamilyOf(null)).isFalse();
    }
    @Test void noAuthenticationDeniesAllScopedChecks() {
        SecurityContextHolder.clearContext();
        assertThat(access.isAdmin()).isFalse();
        assertThat(access.isStaff()).isFalse();
        assertThat(access.hasRole("ADMIN")).isFalse();
        assertThat(access.hasAnyRole("ADMIN", "COACH")).isFalse();
        assertThat(access.canAccessTeam(UUID.randomUUID())).isFalse();
        assertThat(access.canAccessPlayer(UUID.randomUUID())).isFalse();
        assertThat(access.isFamilyOf(UUID.randomUUID())).isFalse();
        assertThat(access.assignedTeamIds()).isEmpty();
    }
}
