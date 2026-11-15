package com.smartfootball.payment;

import com.smartfootball.common.messaging.EventPublisher;
import com.smartfootball.common.tenant.TenantOperations;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;

@Configuration @EnableScheduling
@ConditionalOnProperty(name = "sfa.payment.reminders-enabled", havingValue = "true", matchIfMissing = true)
class OverdueReminders {
    private final TenantOperations tenants;
    private final ReminderBatch batch;
    OverdueReminders(TenantOperations tenants, ReminderBatch batch) { this.tenants = tenants; this.batch = batch; }
    @Scheduled(fixedDelayString = "${sfa.payment.reminder-delay-ms:3600000}", initialDelayString = "${sfa.payment.reminder-delay-ms:3600000}")
    void remind() { tenants.forEachTenant(tenant -> { while (batch.publish() == 100) { /* bounded transaction per page */ } }); }
}

@Service
class ReminderBatch {
    private final PaymentRepository payments;
    private final PaymentService service;
    private final EventPublisher events;
    ReminderBatch(PaymentRepository payments, PaymentService service, EventPublisher events) { this.payments = payments; this.service = service; this.events = events; }
    @Transactional int publish() {
        LocalDate today = LocalDate.now();
        var overdue = payments.overdueForReminder(today, PageRequest.of(0, 100));
        for (Payment payment : overdue) {
            events.publish("payment.overdue", service.event(payment));
            payment.setLastReminderOn(today);
        }
        payments.flush(); return overdue.getNumberOfElements();
    }
}
