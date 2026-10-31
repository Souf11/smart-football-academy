package com.smartfootball.player;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.smartfootball.common.security.Actor;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

class PlayerServiceTest {
    private final PlayerRepository players = mock(PlayerRepository.class);
    private final TeamClient teams = mock(TeamClient.class);
    private final PlayerService service = new PlayerService(players, teams);

    @Test
    void coachCannotCreatePlayerForAnUnassignedTeam() {
        PlayerRequest request = request(UUID.randomUUID());
        assertThatThrownBy(() -> service.create(actor("COACH", UUID.randomUUID(), null), request, "token"))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(players, teams);
    }

    @Test
    void reassignmentCannotTurnAnUnownedPlayerIntoAnOwnedOne() {
        UUID ownedTeam = UUID.randomUUID();
        Player player = new Player(request(UUID.randomUUID()));
        when(players.findById(player.id)).thenReturn(Optional.of(player));
        assertThatThrownBy(() -> service.update(actor("COACH", ownedTeam, null), player.id, request(ownedTeam), "token"))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(teams);
        assertThat(player.teamId).isNotEqualTo(ownedTeam);
    }

    @Test
    void evenAdminCannotReassignAProfileThroughAnUpdate() {
        Player player = new Player(request(UUID.randomUUID()));
        when(players.findById(player.id)).thenReturn(Optional.of(player));
        assertThatThrownBy(() -> service.update(actor("ADMIN", null, null), player.id, request(UUID.randomUUID()), "token"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode().value()).isEqualTo(409));
        verifyNoInteractions(teams);
    }

    @Test
    void parentCanReadAssignedChildButCannotReadRosterOrAnotherChild() {
        Player own = new Player(request(UUID.randomUUID()));
        Player other = new Player(request(own.teamId));
        when(players.findById(own.id)).thenReturn(Optional.of(own));
        when(players.findById(other.id)).thenReturn(Optional.of(other));
        Actor parent = actor("PARENT", null, own.id);
        assertThat(service.get(parent, own.id).id()).isEqualTo(own.id);
        assertThatThrownBy(() -> service.get(parent, other.id)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.list(parent, own.teamId, 0, 20)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.delete(parent, own.id)).isInstanceOf(AccessDeniedException.class);
        verify(players, never()).delete(own);
    }

    @Test
    void coachRosterRequiresExplicitTeamScope() {
        assertThatThrownBy(() -> service.list(actor("COACH", UUID.randomUUID(), null), null, 0, 20))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(players);
    }

    static PlayerRequest request(UUID teamId) {
        return new PlayerRequest(teamId, "Yassine", "Amrani", LocalDate.of(2012, 4, 12), Position.MIDFIELDER, DominantFoot.RIGHT);
    }

    static Actor actor(String role, UUID teamId, UUID playerId) {
        return Actor.from(Jwt.withTokenValue("test-token").header("alg", "none").subject("test-user")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .claim("team_ids", teamId == null ? List.of() : List.of(teamId.toString()))
                .claim("player_ids", playerId == null ? List.of() : List.of(playerId.toString())).build());
    }
}
