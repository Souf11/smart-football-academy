package com.smartfootball.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.smartfootball.common.security.Actor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {
    private final UUID teamId = UUID.randomUUID();
    @Mock MetricRepository repository;
    private AnalyticsService service;

    @BeforeEach
    void setUp() { service = new AnalyticsService(repository); }

    @Test
    void assignedAnalystCanRecordMetricSummary() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        MetricResponse response = service.create(request(), actor("ANALYST", teamId));
        assertThat(response.teamId()).isEqualTo(teamId);
        assertThat(response.value()).isEqualByComparingTo("12.5");
        assertThat(response.recordedAt()).isEqualTo(request().recordedAt());
    }

    @Test
    void coachesCannotCreateMetrics() {
        assertThatThrownBy(() -> service.create(request(), actor("COACH", teamId)))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void analystCannotWriteForAnotherTeam() {
        assertThatThrownBy(() -> service.create(request(), actor("ANALYST", UUID.randomUUID())))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void coachReadsOnlyAnAuthorizedTeam() {
        when(repository.findByTeamId(eq(teamId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new TeamMetric(request()))));
        PagedResponse<MetricResponse> page = service.list(teamId, 0, 20, actor("COACH", teamId));
        assertThat(page.content()).extracting(MetricResponse::teamId).containsExactly(teamId);
        verify(repository).findByTeamId(eq(teamId), any(Pageable.class));
    }

    @Test
    void analystCannotReadAnUnassignedTeam() {
        assertThatThrownBy(() -> service.list(teamId, 0, 20, actor("ANALYST", UUID.randomUUID())))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void playersCannotReadStaffMetricCatalog() {
        assertThatThrownBy(() -> service.list(teamId, 0, 20, actor("PLAYER", teamId)))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void adminCanCreateWithoutTeamClaims() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(service.create(request(), actor("ADMIN")).teamId()).isEqualTo(teamId);
    }

    private CreateMetricRequest request() {
        return new CreateMetricRequest(teamId, "distance_km", new BigDecimal("12.5"),
                Instant.parse("2026-10-30T12:00:00Z"));
    }

    private Actor actor(String role, UUID... teams) {
        return new Actor("subject-1", Set.of(role), Set.of(teams), Set.of());
    }
}
