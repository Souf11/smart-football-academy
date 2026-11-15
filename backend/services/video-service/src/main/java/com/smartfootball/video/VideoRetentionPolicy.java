package com.smartfootball.video;

import com.smartfootball.common.persistence.TenantEntity;
import com.smartfootball.common.tenant.TenantContext;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Entity
@Table(name = "video_retention_policy", uniqueConstraints = @UniqueConstraint(columnNames = "academy_id"))
class VideoRetentionPolicy extends TenantEntity {
    @Column(nullable = false) int rawVideoRetentionDays;
    @Column(nullable = false) UUID lastEventId;
    @Column(nullable = false) Instant lastEventAt;
    protected VideoRetentionPolicy() {}
}
interface VideoRetentionPolicyRepository extends JpaRepository<VideoRetentionPolicy, UUID> {
    Optional<VideoRetentionPolicy> findByAcademyId(UUID academyId);
}
@Service
class RetentionPolicyService {
    private final VideoRetentionPolicyRepository policies;
    private final int defaultDays;
    RetentionPolicyService(VideoRetentionPolicyRepository policies, @Value("${sfa.storage.retention-days:365}") int defaultDays) {
        this.policies = policies; this.defaultDays = defaultDays;
    }
    @Transactional(readOnly = true)
    public int days() {
        return policies.findByAcademyId(TenantContext.requireAcademyId()).map(p -> p.rawVideoRetentionDays).orElse(defaultDays);
    }
    @Transactional
    public void update(UUID eventId, Instant occurredAt, int days) {
        if (days < 1 || days > 3650) throw new IllegalArgumentException("Retention days must be between 1 and 3650");
        VideoRetentionPolicy policy = policies.findByAcademyId(TenantContext.requireAcademyId()).orElseGet(VideoRetentionPolicy::new);
        if (policy.lastEventId != null && (policy.lastEventId.equals(eventId) || !occurredAt.isAfter(policy.lastEventAt))) return;
        policy.rawVideoRetentionDays = days; policy.lastEventId = eventId; policy.lastEventAt = occurredAt;
        policies.save(policy);
    }
}
