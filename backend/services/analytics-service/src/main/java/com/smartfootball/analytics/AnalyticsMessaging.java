package com.smartfootball.analytics;

import tools.jackson.databind.*;
import com.smartfootball.common.tenant.TenantContext;
import com.smartfootball.common.tenant.TenantOperations;
import jakarta.validation.Validator;
import java.util.UUID;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
class AnalyticsMessaging {
    static final String QUEUE = "sfa.analytics.analysis.events";
    @Bean Declarables analyticsTopology() {
        TopicExchange events = new TopicExchange("sfa.analysis.events", true, false);
        DirectExchange dead = new DirectExchange("sfa.analysis.dead", true, false);
        Queue queue = QueueBuilder.durable(QUEUE).deadLetterExchange(dead.getName()).deadLetterRoutingKey(QUEUE).build();
        Queue deadQueue = QueueBuilder.durable(QUEUE + ".dead").build();
        return new Declarables(events, dead, queue, deadQueue,
                BindingBuilder.bind(queue).to(events).with("analysis.requested"),
                BindingBuilder.bind(queue).to(events).with("analysis.completed"),
                BindingBuilder.bind(deadQueue).to(dead).with(QUEUE));
    }
}

@Component
@ConditionalOnProperty(name = "sfa.analysis.result-listener-enabled", havingValue = "true", matchIfMissing = true)
class AnalyticsResultListener {
    private final ObjectMapper mapper;
    private final Validator validator;
    private final AnalysisRequestRepository requests;
    private final AnalyticsService service;
    private final TransactionTemplate transaction;
    private final TenantOperations tenants;
    AnalyticsResultListener(ObjectMapper mapper, Validator validator, AnalysisRequestRepository requests,
                            AnalyticsService service, TransactionTemplate transaction, TenantOperations tenants) {
        this.mapper = mapper; this.validator = validator; this.requests = requests; this.service = service; this.transaction = transaction;
        this.tenants = tenants;
    }
    @RabbitListener(queues = AnalyticsMessaging.QUEUE)
    public void receive(Message message) {
        try {
            JsonNode node = mapper.readTree(message.getBody());
            UUID academyId = UUID.fromString(node.path("academyId").asString(""));
            TenantContext.runAs(academyId, () -> {
                tenants.register(academyId);
                transaction.executeWithoutResult(ignored -> ingest(node));
            });
        } catch (IllegalArgumentException | tools.jackson.core.JacksonException ex) {
            throw new AmqpRejectAndDontRequeueException("Invalid analysis event", ex);
        }
    }
    private void ingest(JsonNode node) {
        if (node.path("schemaVersion").asInt() != 1) throw new IllegalArgumentException("Unsupported analysis event version");
        if (node.path("type").asString("").equals("analysis.requested")) {
            UUID jobId = UUID.fromString(node.path("jobId").asString(""));
            if (requests.existsById(jobId)) return;
            AnalysisRequest request = new AnalysisRequest();
            request.assignRequest(jobId, java.time.Instant.parse(node.path("createdAt").asString("")));
            request.videoId = UUID.fromString(node.path("videoId").asString(""));
            request.teamId = UUID.fromString(node.path("teamId").asString(""));
            if (node.hasNonNull("matchId")) request.matchId = UUID.fromString(node.path("matchId").asString(""));
            request.title = node.path("title").asString(""); request.category = node.path("category").asString("");
            if (request.title.isBlank() || request.title.length() > 200 || request.category.isBlank() || request.category.length() > 30)
                throw new IllegalArgumentException("Invalid request metadata");
            requests.save(request);
        } else if (node.path("type").asString("").equals("analysis.completed")) {
            try {
                AnalyticsDtos.Completion event = mapper.treeToValue(node, AnalyticsDtos.Completion.class);
                if (!validator.validate(event).isEmpty()) throw new IllegalArgumentException("Invalid analysis metrics");
                service.ingest(event);
            } catch (tools.jackson.core.JacksonException ex) { throw new IllegalArgumentException("Invalid analysis result", ex); }
        } else throw new IllegalArgumentException("Unsupported analysis event type");
    }
}
