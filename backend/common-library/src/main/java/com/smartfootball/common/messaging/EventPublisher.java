package com.smartfootball.common.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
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
        catch (JsonProcessingException e) { throw new IllegalArgumentException("The event cannot be serialized.", e); }
    }
}
