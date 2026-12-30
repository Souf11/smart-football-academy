package com.smartfootball.video;

import tools.jackson.databind.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import com.smartfootball.common.tenant.TenantContext;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.concurrent.TimeUnit;

@Configuration
class AnalysisMessaging {
    static final String EXCHANGE = "sfa.analysis.events";
    static final String REQUEST_QUEUE = "sfa.analysis.requests";
    static final String RESULT_QUEUE = "sfa.video.analysis.results";
    @Bean Declarables videoTopology() {
        TopicExchange events = new TopicExchange(EXCHANGE, true, false);
        DirectExchange dead = new DirectExchange("sfa.analysis.dead", true, false);
        Queue requests = QueueBuilder.durable(REQUEST_QUEUE).deadLetterExchange(dead.getName()).deadLetterRoutingKey(REQUEST_QUEUE).build();
        Queue results = QueueBuilder.durable(RESULT_QUEUE).deadLetterExchange(dead.getName()).deadLetterRoutingKey(RESULT_QUEUE).build();
        Queue requestDead = QueueBuilder.durable(REQUEST_QUEUE + ".dead").build();
        Queue resultDead = QueueBuilder.durable(RESULT_QUEUE + ".dead").build();
        Queue analytics = QueueBuilder.durable("sfa.analytics.analysis.events").deadLetterExchange(dead.getName()).deadLetterRoutingKey("sfa.analytics.analysis.events").build();
        Queue analyticsDead = QueueBuilder.durable("sfa.analytics.analysis.events.dead").build();
        return new Declarables(events, dead, requests, results, requestDead, resultDead, analytics, analyticsDead,
                BindingBuilder.bind(requests).to(events).with("analysis.requested"),
                BindingBuilder.bind(results).to(events).with("analysis.completed"),
                BindingBuilder.bind(results).to(events).with("analysis.failed"),
                BindingBuilder.bind(requestDead).to(dead).with(REQUEST_QUEUE),
                BindingBuilder.bind(resultDead).to(dead).with(RESULT_QUEUE),
                BindingBuilder.bind(analytics).to(events).with("analysis.requested"),
                BindingBuilder.bind(analytics).to(events).with("analysis.completed"),
                BindingBuilder.bind(analyticsDead).to(dead).with("sfa.analytics.analysis.events"));
    }
}

@Component
class AnalysisPublisher {
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    AnalysisPublisher(RabbitTemplate rabbit, ObjectMapper mapper) { this.rabbit = rabbit; this.mapper = mapper; }
    void publish(AnalysisJob job, VideoAsset video) throws Exception {
        var body = mapper.createObjectNode();
        body.put("schemaVersion", 1).put("eventId", job.getId().toString()).put("type", "analysis.requested")
                .put("academyId", TenantContext.requireAcademyId().toString())
                .put("jobId", job.getId().toString()).put("videoId", video.getId().toString()).put("teamId", video.teamId.toString())
                .put("title", video.title).put("category", video.category)
                .put("objectKey", video.objectKey).put("createdAt", job.getCreatedAt().toString());
        if (video.matchId != null) body.put("matchId", video.matchId.toString());
        if (video.calibration != null) body.set("calibration", mapper.valueToTree(video.calibration));
        CorrelationData confirmation = new CorrelationData(job.getId().toString());
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setMessageId(job.getId().toString());
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        rabbit.setMandatory(true);
        rabbit.send(AnalysisMessaging.EXCHANGE, "analysis.requested", new Message(mapper.writeValueAsBytes(body), properties), confirmation);
        var ack = confirmation.getFuture().get(10, TimeUnit.SECONDS);
        if (!ack.ack() || confirmation.getReturned() != null) throw new IllegalStateException("Analysis request was not accepted by the broker");
    }
}

@Component
@ConditionalOnProperty(name = "sfa.analysis.result-listener-enabled", havingValue = "true", matchIfMissing = true)
class VideoResultListener {
    private final AnalysisJobRepository jobs;
    private final ObjectMapper mapper;
    private final org.springframework.transaction.support.TransactionTemplate transaction;
    VideoResultListener(AnalysisJobRepository jobs, ObjectMapper mapper, org.springframework.transaction.support.TransactionTemplate transaction) {
        this.jobs = jobs; this.mapper = mapper; this.transaction = transaction;
    }
    @RabbitListener(queues = AnalysisMessaging.RESULT_QUEUE)
    public void receive(Message message) {
        try {
            JsonNode event = mapper.readTree(message.getBody());
            UUID tenant = UUID.fromString(event.path("academyId").asString(""));
            TenantContext.runAs(tenant, () -> transaction.executeWithoutResult(ignored -> process(event)));
        } catch (IllegalArgumentException | tools.jackson.core.JacksonException ex) {
            throw new AmqpRejectAndDontRequeueException("Invalid analysis result", ex);
        }
    }
    private void process(JsonNode event) {
            if (event.path("schemaVersion").asInt() != 1) throw new IllegalArgumentException("Unsupported schema");
            UUID jobId = UUID.fromString(event.path("jobId").asString(""));
            AnalysisJob job = jobs.lockById(jobId).orElseThrow(() -> new IllegalArgumentException("Unknown job"));
            if (!job.videoId.equals(UUID.fromString(event.path("videoId").asString("")))
                    || !job.teamId.equals(UUID.fromString(event.path("teamId").asString("")))) {
                throw new IllegalArgumentException("Result does not match requested video/team");
            }
            String type = event.path("type").asString("");
            boolean lateSuccess = AnalysisTimeout.TIMED_OUT.equals(job.lastError) && type.equals("analysis.completed");
            if (job.status == AnalysisJob.Status.SUCCEEDED || (job.status == AnalysisJob.Status.FAILED && !lateSuccess)) return;
            if (!type.equals("analysis.completed") && !type.equals("analysis.failed")) throw new IllegalArgumentException("Invalid result type");
            job.status = type.equals("analysis.completed") ? AnalysisJob.Status.SUCCEEDED : AnalysisJob.Status.FAILED;
            job.completedAt = Instant.now();
            String reason = event.path("reason").asString("");
            job.lastError = !type.equals("analysis.failed") ? null : reason.isBlank() ? "Worker reported analysis failure"
                    : reason.substring(0, Math.min(500, reason.length()));
    }
}
