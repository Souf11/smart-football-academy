package com.smartfootball.common.persistence;

import com.smartfootball.common.tenant.TenantContext;
import jakarta.persistence.*;
import org.hibernate.annotations.TenantId;
import java.time.Instant;
import java.util.UUID;

@MappedSuperclass
public abstract class TenantEntity {
    @Id protected UUID id = UUID.randomUUID();
    @TenantId @Column(name = "academy_id", nullable = false, updatable = false)
    protected UUID academyId;
    @Version protected Long version;
    @Column(name = "created_at", nullable = false, updatable = false) protected Instant createdAt;
    @Column(name = "updated_at", nullable = false) protected Instant updatedAt;

    @PrePersist
    protected void initializeTenantEntity() {
        UUID tenant = TenantContext.requireAcademyId();
        if (academyId != null && !academyId.equals(tenant)) throw new IllegalStateException("Cross-academy write denied.");
        academyId = tenant;
        createdAt = updatedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }
    @PreUpdate
    protected void updateTenantEntity() { updatedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS); }
    public UUID getId() { return id; }
    public UUID getAcademyId() { return academyId; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
