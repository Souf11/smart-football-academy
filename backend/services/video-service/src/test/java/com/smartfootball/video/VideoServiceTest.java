package com.smartfootball.video;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.smartfootball.common.security.Actor;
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
class VideoServiceTest {
    private final UUID teamId = UUID.randomUUID();
    @Mock VideoRepository repository;
    private VideoService service;

    @BeforeEach
    void setUp() { service = new VideoService(repository); }

    @Test
    void coachCanRecordMetadataForAssignedTeam() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        VideoResponse response = service.create(request(), actor("COACH", teamId));
        assertThat(response.teamId()).isEqualTo(teamId);
        assertThat(response.objectKey()).isEqualTo("team/match.mp4");
        assertThat(response.id()).isNotNull();
    }

    @Test
    void analystsCannotCreateVideos() {
        assertThatThrownBy(() -> service.create(request(), actor("ANALYST", teamId)))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void coachCannotWriteAnotherTeamsMetadata() {
        assertThatThrownBy(() -> service.create(request(), actor("COACH", UUID.randomUUID())))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void analystListsOnlyTheRequestedAuthorizedTeam() {
        VideoMetadata video = new VideoMetadata(request());
        when(repository.findByTeamId(eq(teamId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(video)));
        PagedResponse<VideoResponse> page = service.list(teamId, 0, 20, actor("ANALYST", teamId));
        assertThat(page.content()).extracting(VideoResponse::teamId).containsExactly(teamId);
        verify(repository).findByTeamId(eq(teamId), any(Pageable.class));
    }

    @Test
    void unauthorizedTeamReadDoesNotReachRepository() {
        assertThatThrownBy(() -> service.list(teamId, 0, 20, actor("COACH", UUID.randomUUID())))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void playersCannotReadStaffVideoCatalog() {
        assertThatThrownBy(() -> service.list(teamId, 0, 20, actor("PLAYER", teamId)))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void adminCanCreateWithoutTeamClaims() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(service.create(request(), actor("ADMIN")).teamId()).isEqualTo(teamId);
    }

    private CreateVideoRequest request() {
        return new CreateVideoRequest(teamId, "Training match", "team/match.mp4");
    }

    private Actor actor(String role, UUID... teams) {
        return new Actor("subject-1", Set.of(role), Set.of(teams), Set.of());
    }
}
