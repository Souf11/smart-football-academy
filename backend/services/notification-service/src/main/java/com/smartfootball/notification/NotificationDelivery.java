package com.smartfootball.notification;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="notification_deliveries",uniqueConstraints=@UniqueConstraint(columnNames={"announcement_id","recipient_subject","channel"}))
class NotificationDelivery extends TenantEntity {
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="announcement_id",nullable=false) Announcement announcement;
    @Column(nullable=false,length=255) String recipientSubject;
    @Column(length=320) String destination;
    @Enumerated(EnumType.STRING) @Column(nullable=false) NotificationChannel channel;
    @Enumerated(EnumType.STRING) @Column(nullable=false) DeliveryStatus status;
    @Column(nullable=false) int attempts;
    @Column(nullable=false) Instant nextAttemptAt=Instant.now();
    Instant deliveredAt;
    Instant readAt;
    @Column(length=500) String failureReason;
    protected NotificationDelivery() {}
}

enum NotificationChannel { IN_APP, EMAIL, PUSH, SMS, WHATSAPP }
enum DeliveryStatus { PENDING, RETRY, DELIVERED, FAILED, UNSUPPORTED, SKIPPED }
