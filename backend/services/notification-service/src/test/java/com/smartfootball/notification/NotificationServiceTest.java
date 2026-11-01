package com.smartfootball.notification;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {
    @Mock NotificationRepository repository;
    private NotificationService service;

    @BeforeEach
    void setUp() { service = new NotificationService(repository); }

    @Test
    void adminCanCreateAnInboxRecord() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        NotificationResponse response = service.create(request(), actor("admin-subject", "ADMIN"));
        assertThat(response.recipientSubject()).isEqualTo("player-subject");
        assertThat(response.title()).isEqualTo("Training update");
        assertThat(response.id()).isNotNull();
    }

    @Test
    void coachCannotTargetArbitraryRecipients() {
        assertThatThrownBy(() -> service.create(request(), actor("coach-subject", "COACH")))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void playerCannotCreateNotifications() {
        assertThatThrownBy(() -> service.create(request(), actor("player-subject", "PLAYER")))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void inboxAlwaysUsesAuthenticatedSubject() {
        when(repository.findByRecipientSubject(eq("player-subject"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new InboxNotification(request()))));
        PagedResponse<NotificationResponse> page = service.inbox(0, 20, actor("player-subject", "PLAYER"));
        assertThat(page.content()).extracting(NotificationResponse::recipientSubject).containsExactly("player-subject");
        verify(repository).findByRecipientSubject(eq("player-subject"), any(Pageable.class));
    }

    @Test
    void adminInboxIsStillScopedToTheirOwnSubject() {
        when(repository.findByRecipientSubject(eq("admin-subject"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        assertThat(service.inbox(0, 20, actor("admin-subject", "ADMIN")).content()).isEmpty();
        verify(repository).findByRecipientSubject(eq("admin-subject"), any(Pageable.class));
    }

    @Test
    void anyAuthenticatedSubjectCanReadTheirOwnInbox() {
        when(repository.findByRecipientSubject(eq("subject-without-role"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        assertThat(service.inbox(0, 20, actor("subject-without-role")).content()).isEmpty();
    }

    private CreateNotificationRequest request() {
        return new CreateNotificationRequest("player-subject", "Training update", "Training starts at 10:00.");
    }

    private Actor actor(String subject, String... roles) {
        return new Actor(subject, Set.of(roles), Set.of(), Set.of());
    }
}
