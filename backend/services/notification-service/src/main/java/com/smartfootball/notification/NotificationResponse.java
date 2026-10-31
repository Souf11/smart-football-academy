package com.smartfootball.notification;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, String recipientSubject, String title, String message, Instant createdAt) {
    static NotificationResponse from(InboxNotification notification) {
        return new NotificationResponse(notification.id, notification.recipientSubject,
                notification.title, notification.message, notification.createdAt);
    }
}
