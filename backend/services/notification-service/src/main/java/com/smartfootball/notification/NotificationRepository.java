package com.smartfootball.notification;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface NotificationRepository extends JpaRepository<InboxNotification, UUID> {
    Page<InboxNotification> findByRecipientSubject(String recipientSubject, Pageable pageable);
}
