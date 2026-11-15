package com.smartfootball.notification;

import com.smartfootball.common.tenant.TenantOperations;
import java.time.Instant;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name="sfa.notifications.delivery.enabled",havingValue="true",matchIfMissing=true)
class DeliveryWorker {
    private final TenantOperations tenants;
    private final DeliveryProcessor processor;
    DeliveryWorker(TenantOperations tenants,DeliveryProcessor processor) { this.tenants=tenants; this.processor=processor; }
    @Scheduled(fixedDelayString="${sfa.notifications.delivery.poll-ms:5000}")
    public void deliver() { tenants.forEachTenant(tenant->processor.process()); }
}

@Service
class DeliveryProcessor {
    private final NotificationDeliveryRepository deliveries;
    private final DeliveryProviders providers;
    DeliveryProcessor(NotificationDeliveryRepository deliveries,DeliveryProviders providers) { this.deliveries=deliveries; this.providers=providers; }
    @Transactional
    public void process() {
        for(NotificationDelivery d:deliveries.pending(Set.of(DeliveryStatus.PENDING,DeliveryStatus.RETRY),Instant.now(),PageRequest.of(0,20))) {
            if(!providers.supported(d.channel)) { d.status=DeliveryStatus.UNSUPPORTED; d.failureReason="Delivery provider is not configured"; continue; }
            d.attempts++;
            try {
                providers.send(d); d.status=DeliveryStatus.DELIVERED; d.deliveredAt=Instant.now(); d.failureReason=null;
            } catch(Exception failure) {
                d.failureReason="Email delivery failed"; d.status=d.attempts>=5 ? DeliveryStatus.FAILED : DeliveryStatus.RETRY;
                d.nextAttemptAt=Instant.now().plusSeconds(Math.min(3600,30L*(1L<<d.attempts)));
            }
        }
        deliveries.flush();
    }
}
