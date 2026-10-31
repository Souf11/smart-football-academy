package com.smartfootball.common.security;

import static org.assertj.core.api.Assertions.*;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

class ActorTest {
    private static final UUID TEAM = UUID.randomUUID();
    private static final UUID PLAYER = UUID.randomUUID();

    private Jwt token(String role) {
        return Jwt.withTokenValue("verified").header("alg", "RS256").subject("user-123")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .claim("team_ids", List.of(TEAM.toString(), "not-a-uuid"))
                .claim("player_ids", List.of(PLAYER.toString())).build();
    }

    @Test
    void coachCanAccessAssignedTeamAndPlayerButNotAnotherTeam() {
        Actor actor = Actor.from(token("COACH"));
        actor.requireRole("COACH");
        actor.requireTeam(TEAM);
        actor.requirePlayer(PLAYER, TEAM);
        assertThat(actor.teamIds()).containsExactly(TEAM);
        assertThatThrownBy(() -> actor.requireTeam(UUID.randomUUID())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> actor.requirePlayer(PLAYER, UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> actor.requireRole("ANALYST")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void parentCannotUseTeamClaimToReadOtherChildren() {
        Actor actor = Actor.from(token("PARENT"));
        actor.requirePlayer(PLAYER, UUID.randomUUID());
        assertThatThrownBy(() -> actor.requirePlayer(UUID.randomUUID(), TEAM))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> actor.requireRole("COACH")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void noClaimsMeansNoResourceAccessAndAdminHasExplicitGlobalAccess() {
        Actor unassigned = Actor.from(Jwt.withTokenValue("x").header("alg", "RS256").subject("user").build());
        assertThatThrownBy(() -> unassigned.requireTeam(TEAM)).isInstanceOf(AccessDeniedException.class);
        Actor admin = Actor.from(token("ADMIN"));
        admin.requireTeam(UUID.randomUUID());
        admin.requirePlayer(UUID.randomUUID(), UUID.randomUUID());
        admin.requireRole("ADMIN");
    }

    @Test
    void validatorRequiresCorrectIssuerAudienceExpiryAndSubject() {
        var validator = JwtSupport.validator("https://id.example/realm", "sfa-backend");
        Instant now = Instant.now();
        Jwt valid = Jwt.withTokenValue("x").header("alg", "RS256").subject("user")
                .issuer("https://id.example/realm").audience(List.of("sfa-backend"))
                .issuedAt(now.minusSeconds(60)).expiresAt(now.plusSeconds(300)).build();
        assertThat(validator.validate(valid).hasErrors()).isFalse();
        Jwt wrongAudience = Jwt.withTokenValue("x").header("alg", "RS256").subject("user")
                .issuer("https://id.example/realm").audience(List.of("account"))
                .issuedAt(now.minusSeconds(60)).expiresAt(now.plusSeconds(300)).build();
        assertThat(validator.validate(wrongAudience).hasErrors()).isTrue();
        Jwt expired = Jwt.withTokenValue("x").header("alg", "RS256").subject("user")
                .issuer("https://id.example/realm").audience(List.of("sfa-backend"))
                .issuedAt(now.minusSeconds(600)).expiresAt(now.minusSeconds(300)).build();
        assertThat(validator.validate(expired).hasErrors()).isTrue();
        Jwt wrongIssuer = Jwt.withTokenValue("x").header("alg", "RS256").subject("user")
                .issuer("https://untrusted.example").audience(List.of("sfa-backend"))
                .expiresAt(now.plusSeconds(300)).build();
        assertThat(validator.validate(wrongIssuer).hasErrors()).isTrue();
        assertThat(JwtSupport.authorities().convert(token("COACH")))
                .extracting(Object::toString).contains("ROLE_COACH");
    }
}
