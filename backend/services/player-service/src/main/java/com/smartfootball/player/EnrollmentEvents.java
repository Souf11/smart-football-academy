package com.smartfootball.player;

import com.smartfootball.common.messaging.DomainEvent;
import com.smartfootball.common.messaging.MessagingConfiguration;
import com.smartfootball.common.persistence.TenantEntity;
import com.smartfootball.common.tenant.TenantContext;
import jakarta.persistence.*;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.UUID;

@Entity @Table(name = "player_payment_inbox")
class ProcessedPlayerPayment extends TenantEntity {
    @Column(nullable = false) UUID eventId;
    protected ProcessedPlayerPayment() {}
    ProcessedPlayerPayment(UUID eventId) { this.eventId = eventId; }
}
interface ProcessedPlayerPaymentRepository extends JpaRepository<ProcessedPlayerPayment, UUID> { boolean existsByEventId(UUID eventId); }

@Configuration
class EnrollmentMessaging {
    @Bean Declarables enrollmentBindings() {
        Queue queue = QueueBuilder.durable("sfa.academy.enrollment").deadLetterExchange("sfa.academy.enrollment.dlx").build();
        DirectExchange dead = new DirectExchange("sfa.academy.enrollment.dlx");
        Queue deadQueue = QueueBuilder.durable("sfa.academy.enrollment.dead").build();
        TopicExchange domain = new TopicExchange(MessagingConfiguration.DOMAIN_EXCHANGE, true, false);
        return new Declarables(queue, dead, deadQueue, BindingBuilder.bind(deadQueue).to(dead).with("sfa.academy.enrollment"),
                BindingBuilder.bind(queue).to(domain).with("payment.received"), BindingBuilder.bind(queue).to(domain).with("payment.failed"));
    }
}

@Service
class EnrollmentEvents {
    private final ProcessedPlayerPaymentRepository inbox;
    private final PlayerService players;
    private final TransactionTemplate transactions;
    EnrollmentEvents(ProcessedPlayerPaymentRepository inbox, PlayerService players, PlatformTransactionManager manager) {
        this.inbox = inbox; this.players = players; this.transactions = new TransactionTemplate(manager);
    }
    @RabbitListener(queues = "sfa.academy.enrollment", autoStartup = "${sfa.messaging.listeners-enabled:true}")
    public void receive(DomainEvent event) {
        if (event.version() != 1 || event.eventId() == null || event.academyId() == null
                || !(event.type().equals("payment.received") || event.type().equals("payment.failed")))
            throw new IllegalArgumentException("Unsupported payment event");
        UUID playerId = UUID.fromString(event.payload().path("playerId").asString(""));
        TenantContext.runAs(event.academyId(), () -> transactions.executeWithoutResult(status -> {
            if (inbox.existsByEventId(event.eventId())) return;
            players.paymentReceived(playerId, event.type().equals("payment.received"));
            inbox.saveAndFlush(new ProcessedPlayerPayment(event.eventId()));
        }));
    }
}
