package com.smartfootball.training;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScheduleServiceTest {
    private final UUID team = UUID.randomUUID();
    @Mock ScheduleRepository repository;
    @Mock TeamDirectory directory;
    private ScheduleService service;

    @BeforeEach
    void setUp() { service = new ScheduleService(repository, directory); }

    @Test
    void coachCreatesTrainingForAssignedTeamAndDirectoryReceivesOriginalToken() {
        Jwt jwt = jwt("COACH", team);
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var created = service.create(ActivityType.TRAINING, request(team, null), jwt);

        assertThat(created.id()).isNotNull();
        assertThat(created.title()).isEqualTo("Ball control");
        assertThat(created.teamId()).isEqualTo(team);
        assertThat(created.opponent()).isNull();
        verify(directory).requireActiveExists(team, jwt);
    }

    @Test
    void coachCannotCreateScheduleForAnotherTeam() {
        assertThatThrownBy(() -> service.create(ActivityType.TRAINING,
                request(UUID.randomUUID(), null), jwt("COACH", team)))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository, directory);
    }

    @Test
    void playersCannotManageSchedulesEvenWithMatchingTeamClaim() {
        assertThatThrownBy(() -> service.create(ActivityType.TRAINING, request(team, null), jwt("PLAYER", team)))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository, directory);
    }

    @Test
    void matchesRequireAnOpponentAndTrainingRejectsAnOpponent() {
        assertThatThrownBy(() -> service.create(ActivityType.MATCH, request(team, "  "), jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("opponent is required");
        assertThatThrownBy(() -> service.create(ActivityType.TRAINING, request(team, "Other academy"), jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("only available for matches");
        verifyNoInteractions(repository, directory);
    }

    @Test
    void adminCreatesMatchForAnyTeam() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var response = service.create(ActivityType.MATCH, request(team, "  City Academy  "), jwt("ADMIN"));
        assertThat(response.opponent()).isEqualTo("City Academy");
    }

    @Test
    void coachListRequiresAnExplicitAssignedTeam() {
        assertThatThrownBy(() -> service.list(ActivityType.TRAINING, null, 0, 20, jwt("COACH", team)))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("teamId is required");
        assertThatThrownBy(() -> service.list(ActivityType.TRAINING, UUID.randomUUID(), 0, 20, jwt("COACH", team)))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void listRejectsUnboundedPagination() {
        assertThatThrownBy(() -> service.list(ActivityType.TRAINING, team, 0, 101, jwt("ADMIN")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(ActivityType.TRAINING, team, -1, 20, jwt("ADMIN")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(ActivityType.TRAINING, team, Integer.MAX_VALUE, 100, jwt("ADMIN")))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void coachQueryIsFilteredByTheVerifiedTeam() {
        var activity = new ScheduledActivity(ActivityType.TRAINING, request(team, null));
        when(repository.findAllByTypeAndTeamId(eq(ActivityType.TRAINING), eq(team), any()))
                .thenReturn(new PageImpl<>(List.of(activity)));

        var response = service.list(ActivityType.TRAINING, team, 0, 20, jwt("COACH", team));

        assertThat(response.content()).extracting(ScheduleResponse::teamId).containsExactly(team);
        verify(repository, never()).findAllByType(any(), any());
    }

    @Test
    void adminMayQueryAllTeams() {
        when(repository.findAllByType(eq(ActivityType.MATCH), any())).thenReturn(new PageImpl<>(List.of()));
        assertThat(service.list(ActivityType.MATCH, null, 0, 20, jwt("ADMIN")).content()).isEmpty();
        verify(repository).findAllByType(eq(ActivityType.MATCH), any());
    }

    @Test
    void foreignTeamReadAndDeleteAreForbidden() {
        var activity = new ScheduledActivity(ActivityType.MATCH, request(team, "City Academy"));
        when(repository.findByIdAndType(activity.id(), ActivityType.MATCH)).thenReturn(Optional.of(activity));
        Jwt foreignCoach = jwt("COACH", UUID.randomUUID());

        assertThatThrownBy(() -> service.get(ActivityType.MATCH, activity.id(), foreignCoach))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.delete(ActivityType.MATCH, activity.id(), foreignCoach))
                .isInstanceOf(AccessDeniedException.class);
        verify(repository, never()).delete(any());
    }

    @Test
    void updateCannotMoveActivityBetweenTeams() {
        var activity = new ScheduledActivity(ActivityType.TRAINING, request(team, null));
        when(repository.findByIdAndType(activity.id(), ActivityType.TRAINING)).thenReturn(Optional.of(activity));

        assertThatThrownBy(() -> service.update(ActivityType.TRAINING, activity.id(),
                request(UUID.randomUUID(), null), jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("cannot be changed");
        verify(repository, never()).save(any());
    }

    @Test
    void assignedCoachUpdatesAndDeletesActivity() {
        var activity = new ScheduledActivity(ActivityType.MATCH, request(team, "First academy"));
        when(repository.findByIdAndType(activity.id(), ActivityType.MATCH)).thenReturn(Optional.of(activity));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var updated = service.update(ActivityType.MATCH, activity.id(), request(team, "Second academy"), jwt("COACH", team));
        assertThat(updated.id()).isEqualTo(activity.id());
        assertThat(updated.opponent()).isEqualTo("Second academy");
        service.delete(ActivityType.MATCH, activity.id(), jwt("COACH", team));
        verify(repository).delete(activity);
    }

    @Test
    void activityTypesCannotBeReadThroughTheWrongEndpoint() {
        UUID id = UUID.randomUUID();
        when(repository.findByIdAndType(id, ActivityType.MATCH)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get(ActivityType.MATCH, id, jwt("ADMIN")))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("not found");
    }

    private ScheduleRequest request(UUID teamId, String opponent) {
        return new ScheduleRequest(teamId, " Ball control ", Instant.parse("2026-11-02T14:00:00Z"),
                90, " Main pitch ", opponent);
    }

    static Jwt jwt(String role, UUID... teams) {
        return Jwt.withTokenValue("test-token").header("alg", "RS256").subject("test-subject")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .claim("team_ids", java.util.Arrays.stream(teams).map(UUID::toString).toList()).build();
    }
}
