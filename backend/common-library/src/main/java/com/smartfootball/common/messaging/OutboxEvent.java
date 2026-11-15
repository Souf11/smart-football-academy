package com.smartfootball.common.messaging;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "domain_outbox")
public class OutboxEvent extends TenantEntity {
    @Column(nullable = false, length = 120) String eventType;
    @Column(nullable = false, columnDefinition = "text") String payload;
    @Column(nullable = false) int attempts;
    @Column(nullable = false) Instant availableAt;
    Instant publishedAt;
    protected OutboxEvent() {}
    OutboxEvent(String type, String payload) { eventType = type; this.payload = payload; availableAt = Instant.now(); }
}
