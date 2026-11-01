package com.smartfootball.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.smartfootball.common.security.Actor;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

class AcademyServiceTest {
    private final AcademyRepository academies = mock(AcademyRepository.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private AcademyService service;

    @BeforeEach
    void setUp() { service = new AcademyService(academies, teams); }

    @Test
    void coachRosterQueriesAreLimitedToTrustedTeamClaims() {
        UUID own = UUID.randomUUID();
        when(teams.findByIdInAndArchivedFalse(eq(java.util.Set.of(own)), any())).thenReturn(new PageImpl<>(List.of()));
        assertThat(service.listTeams(actor("COACH", own), null, 0, 20).content()).isEmpty();
        verify(teams).findByIdInAndArchivedFalse(eq(java.util.Set.of(own)), any());
    }

    @Test
    void coachCannotReadOrCreateAnotherTeam() {
        assertThatThrownBy(() -> service.team(actor("COACH", UUID.randomUUID()), UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.createTeam(actor("COACH", UUID.randomUUID()),
                new TeamRequest(UUID.randomUUID(), "U15 A", TeamCategory.U15, "2026-2027")))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(academies, teams);
    }

    @Test
    void academyWithTeamsCannotBeDeleted() {
        Academy academy = new Academy(new AcademyRequest("Academy", "Casablanca"));
        when(academies.findById(academy.id)).thenReturn(Optional.of(academy));
        when(teams.existsByAcademyIdAndArchivedFalse(academy.id)).thenReturn(true);
        assertThatThrownBy(() -> service.deleteAcademy(actor("ADMIN"), academy.id))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode().value()).isEqualTo(409));
    }

    @Test
    void pageSizeCannotBypassBound() {
        assertThatThrownBy(() -> service.listTeams(actor("ADMIN"), null, 0, 101))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(teams);
    }

    static Actor actor(String role, UUID... teamIds) {
        return Actor.from(Jwt.withTokenValue("test-token").header("alg", "none").subject("test-user")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .claim("team_ids", java.util.Arrays.stream(teamIds).map(UUID::toString).toList()).build());
    }
}
