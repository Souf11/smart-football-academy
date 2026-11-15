package com.smartfootball.notification;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="announcements",uniqueConstraints=@UniqueConstraint(columnNames={"academy_id","operation_id"}))
class Announcement extends TenantEntity {
    @Column(nullable=false) UUID operationId;
    UUID teamId;
    @Column(nullable=false,length=255) String authorSubject;
    @Column(nullable=false,length=160) String title;
    @Column(nullable=false,length=10000) String body;
    @Column(nullable=false,length=100) String requestedChannels;
    @Column(length=255) String directRecipient;
    @Enumerated(EnumType.STRING) @Column(nullable=false) AnnouncementKind kind;
    protected Announcement() {}
}

enum AnnouncementKind { TEAM_ANNOUNCEMENT, DIRECT_MESSAGE, DOMAIN_REMINDER }
