package com.smartfootball.common.messaging;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventPublisher {
    private final OutboxRepository outbox;
    private final ObjectMapper mapper;
    public EventPublisher(OutboxRepository outbox, ObjectMapper mapper) { this.outbox = outbox; this.mapper = mapper; }
    /** Requires the caller's domain transaction, so business data and event commit together. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(String type, Object payload) {
        if (type == null || !type.matches("[a-z][a-z0-9_.-]{1,119}")) throw new IllegalArgumentException("Invalid event type.");
        try { outbox.save(new OutboxEvent(type, mapper.writeValueAsString(payload))); }
        catch (JacksonException e) { throw new IllegalArgumentException("The event cannot be serialized.", e); }
    }
}
