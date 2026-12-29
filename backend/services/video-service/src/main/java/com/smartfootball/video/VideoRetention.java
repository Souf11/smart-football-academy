package com.smartfootball.video;

import com.smartfootball.common.messaging.EventPublisher;
import com.smartfootball.common.tenant.TenantOperations;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(name = "sfa.storage.retention-enabled", havingValue = "true", matchIfMissing = true)
class VideoRetention {
    private static final Logger LOG = LoggerFactory.getLogger(VideoRetention.class);
    private final VideoRepository videos;
    private final VideoStorage storage;
    private final TenantOperations tenants;
    private final TransactionTemplate transactions;
    private final EventPublisher events;
    private final RetentionPolicyService policy;
    VideoRetention(VideoRepository videos, VideoStorage storage, TenantOperations tenants,
                   TransactionTemplate transactions, EventPublisher events, RetentionPolicyService policy) {
        this.videos = videos; this.storage = storage; this.tenants = tenants; this.transactions = transactions; this.events = events;
        this.policy = policy;
    }
    @Scheduled(fixedDelayString = "${sfa.storage.retention-delay-ms:3600000}")
    public void purge() {
        tenants.forEachTenant(tenant -> {
            Instant now = Instant.now(), cutoff = now.minusSeconds(policy.days() * 86400L);
            var expired = videos.findRetentionCandidates(VideoAsset.State.READY, VideoAsset.State.UPLOADING,
                    cutoff, now, PageRequest.of(0, 100));
            for (var candidate : expired) {
                try { transactions.executeWithoutResult(ignored -> purge(candidate.getId(), cutoff, now)); }
                catch (RuntimeException e) { LOG.error("Retention could not delete video {}; it will be retried", candidate.getId(), e); }
            }
        });
    }
    private void purge(UUID id, Instant cutoff, Instant now) {
        VideoAsset asset = videos.lockById(id).orElseThrow();
        if ((asset.state == VideoAsset.State.READY && asset.getCreatedAt().isBefore(cutoff))
                || (asset.state == VideoAsset.State.UPLOADING && asset.expiresAt.isBefore(now))) {
            if (asset.state == VideoAsset.State.UPLOADING && asset.multipartUploadId != null)
                storage.abortMultipart(asset.objectKey, asset.multipartUploadId);
            else storage.delete(asset.objectKey);
            asset.state = VideoAsset.State.DELETED;
            events.publish("video.retention.deleted", Map.of("videoId", asset.getId(), "teamId", asset.teamId));
        }
    }
}
