package com.smartfootball.identity;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class AuthenticatedUserViewTest {
    @Test void demoTeamNamesAndMalformedScopeValuesAreNotReportedAsAssignments() {
        UUID team = UUID.randomUUID();
        UUID legacyPlayer = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        Jwt token = Jwt.withTokenValue("synthetic").header("alg", "RS256").subject("parent")
                .claim("academy_id", "not-an-academy").claim("team_ids", Arrays.asList("u15", 3, team.toString(), team.toString()))
                .claim("player_ids", player.toString()).claim("player_id", legacyPlayer.toString()).build();
        var view = AuthenticatedUserView.from(token, new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority("ROLE_PARENT"))));
        assertThat(view.teamIds()).containsExactly(team.toString());
        assertThat(view.playerIds()).containsExactly(player.toString(), legacyPlayer.toString());
        assertThat(view.requiresAcademyAssignment()).isTrue();
        assertThat(view.accessReady()).isFalse();
    }
    @Test void unknownAuthoritiesAndClientRoleClaimsCannotAssignAnApplicationRole() {
        Jwt token = Jwt.withTokenValue("synthetic").header("alg", "RS256").subject("unknown")
                .claim("academy_id", UUID.randomUUID().toString()).claim("role", "admin").build();
        var view = AuthenticatedUserView.from(token, new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority("ROLE_NOT_A_REAL_ROLE"))));
        assertThat(view.role()).isNull(); assertThat(view.roles()).isEmpty(); assertThat(view.accessReady()).isFalse();
    }
}
