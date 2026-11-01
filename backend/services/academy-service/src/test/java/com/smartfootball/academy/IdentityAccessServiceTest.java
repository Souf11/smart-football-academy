package com.smartfootball.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class IdentityAccessServiceTest {
    @Mock IdentityAdminClient identities;
    @Mock AcademyService academies;
    @Mock AssignmentPlayerDirectory players;
    private IdentityAccessService service;
    private final UUID subject = UUID.randomUUID();
    private final UUID team = UUID.randomUUID();
    private final UUID player = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new IdentityAccessService(identities, academies, players);
    }

    @Test
    void coachCannotReadOrChangeAnotherIdentityAssignments() {
        Jwt coach = jwt("COACH");
        var input = new AccessAssignmentsRequest(Set.of(team), Set.of(player));
        assertThatThrownBy(() -> service.read(subject, coach)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.replace(subject, input, coach)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(identities, academies, players);
    }

    @Test
    void missingTeamIsBadRequestBeforeIdentityWrite() {
        when(academies.team(any(), any())).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> service.replace(subject, new AccessAssignmentsRequest(Set.of(team), Set.of()), jwt("ADMIN")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(400));
        verifyNoInteractions(identities, players);
    }

    @Test
    void archivedTeamIsRejectedBeforeIdentityWrite() {
        when(academies.team(any(), any())).thenReturn(team(true));
        assertThatThrownBy(() -> service.replace(subject, new AccessAssignmentsRequest(Set.of(team), Set.of()), jwt("ADMIN")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(409));
        verifyNoInteractions(identities, players);
    }

    @Test
    void missingPlayerIsBadRequestBeforeIdentityWrite() {
        when(players.player(any(), any())).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> service.replace(subject, new AccessAssignmentsRequest(Set.of(), Set.of(player)), jwt("ADMIN")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(400));
        verifyNoInteractions(identities, academies);
    }

    @Test
    void archivedPlayerCannotReceiveNewAssignment() {
        when(players.player(any(), any())).thenReturn(new AssignmentPlayerDirectory.PlayerReference(player, team, true));
        assertThatThrownBy(() -> service.replace(subject, new AccessAssignmentsRequest(Set.of(), Set.of(player)), jwt("ADMIN")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(409));
        verifyNoInteractions(identities, academies);
    }

    @Test
    void linkedPlayersArchivedTeamIsRejectedEvenWithoutExplicitTeamAssignment() {
        when(players.player(any(), any())).thenReturn(new AssignmentPlayerDirectory.PlayerReference(player, team, false));
        when(academies.team(any(), any())).thenReturn(team(true));
        assertThatThrownBy(() -> service.replace(subject, new AccessAssignmentsRequest(Set.of(), Set.of(player)), jwt("ADMIN")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(409));
        verifyNoInteractions(identities);
    }

    @Test
    void adminCanAssignOnlyVerifiedExistingActiveReferences() {
        Jwt admin = jwt("ADMIN");
        var request = new AccessAssignmentsRequest(Set.of(team), Set.of(player));
        var result = new UserAssignments(subject.toString(), request.teamIds(), request.playerIds());
        when(academies.team(any(), any())).thenReturn(team(false));
        when(players.player(player, admin)).thenReturn(new AssignmentPlayerDirectory.PlayerReference(player, team, false));
        when(identities.replace(subject, request)).thenReturn(result);
        assertThat(service.replace(subject, request, admin)).isEqualTo(result);
        verify(identities).replace(subject, request);
    }

    @Test
    void adminMayClearAssignmentsWithoutRequiringDeletedHistoricalReferences() {
        var request = new AccessAssignmentsRequest(Set.of(), Set.of());
        var result = new UserAssignments(subject.toString(), Set.of(), Set.of());
        when(identities.replace(subject, request)).thenReturn(result);
        assertThat(service.replace(subject, request, jwt("ADMIN"))).isEqualTo(result);
        verifyNoInteractions(academies, players);
    }

    private TeamResponse team(boolean archived) {
        return new TeamResponse(team, UUID.randomUUID(), "U15", TeamCategory.U15, "2026-2027", archived);
    }

    private Jwt jwt(String role) {
        return Jwt.withTokenValue("caller-token").header("alg", "RS256").subject("admin-subject")
                .claim("realm_access", Map.of("roles", List.of(role))).build();
    }
}
