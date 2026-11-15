package com.smartfootball.common.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfootball.common.tenant.TenantOperations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxDispatcher {
    private static final Logger LOG = LoggerFactory.getLogger(OutboxDispatcher.class);
    private final TenantOperations tenants;
    private final OutboxRepository outbox;
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    private final TransactionTemplate transactions;
    private final boolean enabled;
    public OutboxDispatcher(TenantOperations tenants, OutboxRepository outbox, RabbitTemplate rabbit,
            ObjectMapper mapper, org.springframework.transaction.PlatformTransactionManager manager,
            @Value("${sfa.messaging.dispatch-enabled:true}") boolean enabled) {
        this.tenants = tenants; this.outbox = outbox; this.rabbit = rabbit; this.mapper = mapper;
        this.transactions = new TransactionTemplate(manager); this.enabled = enabled;
    }
    @Scheduled(fixedDelayString = "${sfa.messaging.dispatch-delay-ms:5000}")
    public void dispatch() {
        if (!enabled) return;
        tenants.forEachTenant(tenant -> transactions.executeWithoutResult(status -> {
            for (OutboxEvent event : outbox.ready(Instant.now(), PageRequest.of(0, 20))) {
                try {
                    var envelope = new DomainEvent(event.getId(), 1, event.eventType, tenant, event.getCreatedAt(), mapper.readTree(event.payload));
                    var correlation = new CorrelationData(event.getId().toString());
                    rabbit.convertAndSend(MessagingConfiguration.DOMAIN_EXCHANGE, event.eventType, envelope, correlation);
                    var confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
                    if (!confirm.isAck() || correlation.getReturned() != null) throw new IllegalStateException("Broker did not route and confirm the event.");
                    event.publishedAt = Instant.now();
                } catch (Exception e) {
                    if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                    event.attempts++;
                    event.availableAt = Instant.now().plusSeconds(Math.min(3600, 5L << Math.min(event.attempts, 9)));
                    LOG.warn("Domain event {} publication failed; attempt {} will be retried", event.getId(), event.attempts);
                }
            }
        }));
    }
}
