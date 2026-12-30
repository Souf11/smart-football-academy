package com.smartfootball.video;

import tools.jackson.databind.ObjectMapper;
import com.smartfootball.common.messaging.DomainEvent;
import com.smartfootball.common.tenant.*;
import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.stereotype.Component;

@Configuration
class RetentionSettingsTopology {
    @Bean Declarables videoRetentionTopology() {
        var exchange = new TopicExchange("sfa.domain.events", true, false);
        var dead = new DirectExchange("sfa.video.settings.dead", true, false);
        var queue = QueueBuilder.durable("sfa.video.academy-settings").deadLetterExchange(dead.getName())
                .deadLetterRoutingKey("settings").build();
        var dlq = QueueBuilder.durable("sfa.video.academy-settings.dead").build();
        return new Declarables(exchange, dead, queue, dlq,
                BindingBuilder.bind(queue).to(exchange).with("academy.settings.updated"),
                BindingBuilder.bind(dlq).to(dead).with("settings"));
    }
}
@Component
@ConditionalOnProperty(name = "sfa.analysis.result-listener-enabled", havingValue = "true", matchIfMissing = true)
class RetentionSettingsListener {
    private final ObjectMapper mapper;
    private final RetentionPolicyService policies;
    private final TenantOperations tenants;
    RetentionSettingsListener(ObjectMapper mapper, RetentionPolicyService policies, TenantOperations tenants) {
        this.mapper = mapper; this.policies = policies; this.tenants = tenants;
    }
    @RabbitListener(queues = "sfa.video.academy-settings")
    public void receive(Message message) {
        try {
            DomainEvent event = mapper.readValue(message.getBody(), DomainEvent.class);
            if (event.version() != 1 || !"academy.settings.updated".equals(event.type())
                    || event.eventId() == null || event.academyId() == null || event.occurredAt() == null
                    || event.payload() == null || !event.payload().path("rawVideoRetentionDays").canConvertToInt())
                throw new IllegalArgumentException("Invalid academy settings event");
            TenantContext.runAs(event.academyId(), () -> {
                tenants.register(event.academyId());
                policies.update(event.eventId(), event.occurredAt(), event.payload().path("rawVideoRetentionDays").asInt());
            });
        } catch (IllegalArgumentException | tools.jackson.core.JacksonException ex) {
            throw new AmqpRejectAndDontRequeueException("Invalid academy retention settings", ex);
        }
    }
}
