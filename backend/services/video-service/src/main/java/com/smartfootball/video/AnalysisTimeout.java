package com.smartfootball.video;

import com.smartfootball.common.tenant.TenantOperations;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Fails jobs the worker never answered, so the analysis can be requested again. */
@Component
@ConditionalOnProperty(name = "sfa.analysis.dispatch-enabled", havingValue = "true", matchIfMissing = true)
class AnalysisTimeout {
    static final String TIMED_OUT = "Worker did not answer in time";
    private static final Logger LOG = LoggerFactory.getLogger(AnalysisTimeout.class);
    private final AnalysisJobRepository jobs;
    private final TenantOperations tenants;
    private final TransactionTemplate transactions;
    private final Duration limit;
    AnalysisTimeout(AnalysisJobRepository jobs, TenantOperations tenants, TransactionTemplate transactions,
                    @Value("${sfa.analysis.result-timeout:PT2H}") Duration limit) {
        this.jobs = jobs; this.tenants = tenants; this.transactions = transactions; this.limit = limit;
    }
    @Scheduled(fixedDelayString = "${sfa.analysis.timeout-check-delay-ms:60000}")
    public void expire() {
        tenants.forEachTenant(tenant -> {
            Instant cutoff = Instant.now().minus(limit);
            for (var candidate : jobs.findByStatusAndDispatchedAtBeforeOrderByDispatchedAtAsc(
                    AnalysisJob.Status.DISPATCHED, cutoff, PageRequest.of(0, 100))) {
                transactions.executeWithoutResult(ignored -> {
                    AnalysisJob job = jobs.lockById(candidate.getId()).orElseThrow();
                    if (job.status != AnalysisJob.Status.DISPATCHED) return;
                    job.status = AnalysisJob.Status.FAILED; job.completedAt = Instant.now(); job.lastError = TIMED_OUT;
                    LOG.warn("Analysis job {} timed out after {}", job.getId(), limit);
                });
            }
        });
    }
}
