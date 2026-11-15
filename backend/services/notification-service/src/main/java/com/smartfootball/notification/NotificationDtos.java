package com.smartfootball.notification;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

final class NotificationDtos {
    private NotificationDtos() {}
    record AnnouncementRequest(@NotNull UUID operationId,@NotNull UUID teamId,@NotBlank @Size(max=160) String title,
                               @NotBlank @Size(max=10000) String body,@NotEmpty @Size(max=5) Set<@NotNull NotificationChannel> channels) {}
    record MessageRequest(@NotNull UUID operationId,@NotBlank @Size(max=255) String recipientSubject,
                          @NotBlank @Size(max=160) String title,@NotBlank @Size(max=10000) String body) {}
    record PreferencesRequest(boolean inApp,boolean email,boolean push,boolean sms,boolean whatsapp,@Size(max=4096) String pushToken) {}
    record ContactView(String subject,String email,String phone,Set<UUID> teamIds,Set<UUID> playerIds,
                       boolean inApp,boolean emailEnabled,boolean push,boolean sms,boolean whatsapp) {
        static ContactView of(NotificationContact c) { return new ContactView(c.subject,c.email,c.phone,Set.copyOf(c.teamIds),Set.copyOf(c.playerIds),c.inAppEnabled,c.emailEnabled,c.pushEnabled,c.smsEnabled,c.whatsappEnabled); }
    }
    record AnnouncementView(UUID id,UUID operationId,UUID teamId,String authorSubject,String title,String body,AnnouncementKind kind,Instant createdAt,List<DeliveryView> deliveries) {}
    record DeliveryView(UUID id,String recipientSubject,NotificationChannel channel,DeliveryStatus status,int attempts,String failureReason,Instant deliveredAt) {
        static DeliveryView of(NotificationDelivery d) { return new DeliveryView(d.getId(),d.recipientSubject,d.channel,d.status,d.attempts,d.failureReason,d.deliveredAt); }
    }
    record InboxView(UUID id,UUID announcementId,String authorSubject,String title,String body,AnnouncementKind kind,Instant receivedAt,Instant readAt) {
        static InboxView of(NotificationDelivery d) { return new InboxView(d.getId(),d.announcement.getId(),d.announcement.authorSubject,d.announcement.title,d.announcement.body,d.announcement.kind,d.getCreatedAt(),d.readAt); }
    }
    record UnreadView(long unread) {}
    record ContactSummary(String subject,boolean staff,boolean parent) {}
}
