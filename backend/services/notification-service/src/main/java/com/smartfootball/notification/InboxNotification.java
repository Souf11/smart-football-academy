package com.smartfootball.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inbox_notifications")
class InboxNotification {
    @Id
    UUID id;
    @Column(nullable = false, length = 200)
    String recipientSubject;
    @Column(nullable = false, length = 200)
    String title;
    @Column(nullable = false, length = 2000)
    String message;
    @Column(nullable = false)
    Instant createdAt;

    protected InboxNotification() { }

    InboxNotification(CreateNotificationRequest request) {
        id = UUID.randomUUID();
        recipientSubject = request.recipientSubject().trim();
        title = request.title().trim();
        message = request.message().trim();
        createdAt = Instant.now();
    }
}
