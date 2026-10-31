package com.smartfootball.notification;

import com.smartfootball.common.security.Actor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class NotificationService {
    private final NotificationRepository repository;

    NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public NotificationResponse create(CreateNotificationRequest request, Actor actor) {
        // No trusted coach-to-recipient identity mapping exists in this foundation.
        actor.requireRole("ADMIN");
        return NotificationResponse.from(repository.save(new InboxNotification(request)));
    }

    public PagedResponse<NotificationResponse> inbox(int page, int size, Actor actor) {
        return PagedResponse.from(repository.findByRecipientSubject(actor.subject(),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")))
                .map(NotificationResponse::from));
    }
}
