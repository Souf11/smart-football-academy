package com.smartfootball.video;

import java.time.Instant;
import java.util.UUID;
import com.smartfootball.common.tenant.TenantOperations;
import org.slf4j.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** The persisted QUEUED job is the transactional outbox entry. Broker delivery is at least once. */
@Component
@ConditionalOnProperty(name = "sfa.analysis.dispatch-enabled", havingValue = "true", matchIfMissing = true)
class AnalysisDispatcher {
    private static final Logger log = LoggerFactory.getLogger(AnalysisDispatcher.class);
    private final AnalysisJobRepository jobs;
    private final VideoRepository videos;
    private final AnalysisPublisher publisher;
    private final TransactionTemplate transactions;
    private final TenantOperations tenants;
    private final RetentionPolicyService policy;
    AnalysisDispatcher(AnalysisJobRepository jobs, VideoRepository videos, AnalysisPublisher publisher, TransactionTemplate transactions,
                       TenantOperations tenants, RetentionPolicyService policy) {
        this.jobs = jobs; this.videos = videos; this.publisher = publisher; this.transactions = transactions;
        this.tenants = tenants;
        this.policy = policy;
    }
    @Scheduled(fixedDelayString = "${sfa.analysis.dispatch-delay-ms:10000}")
    public void dispatch() {
        tenants.forEachTenant(tenant -> dispatchTenant());
    }
    private void dispatchTenant() {
        for (var candidate : jobs.findByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                AnalysisJob.Status.QUEUED, Instant.now(), PageRequest.of(0, 20))) {
            transactions.executeWithoutResult(ignored -> dispatchOne(candidate.getId()));
        }
    }
    private void dispatchOne(UUID id) {
        AnalysisJob job = jobs.lockById(id).orElseThrow();
        if (job.status != AnalysisJob.Status.QUEUED || job.nextAttemptAt.isAfter(Instant.now())) return;
        job.attempts++;
        try {
            VideoAsset video = videos.findById(job.videoId).orElseThrow();
            if (video.state != VideoAsset.State.READY || video.getCreatedAt().plusSeconds(policy.days() * 86400L).isBefore(Instant.now())) {
                job.status = AnalysisJob.Status.FAILED; job.completedAt = Instant.now();
                job.lastError = "Video is no longer available"; return;
            }
            publisher.publish(job, video);
            job.status = AnalysisJob.Status.DISPATCHED;
            job.dispatchedAt = Instant.now(); job.lastError = null;
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            job.lastError = "Broker unavailable; publication will be retried";
            job.nextAttemptAt = Instant.now().plusSeconds(Math.min(300, 5L << Math.min(job.attempts, 6)));
            log.warn("Analysis dispatch retry for job {} attempt {}", job.getId(), job.attempts);
        }
    }
}
