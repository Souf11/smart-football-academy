package com.smartfootball.common.messaging;

import tools.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;

/** Versioned wire contract. Consumers must deduplicate eventId within academyId. */
public record DomainEvent(UUID eventId, int version, String type, UUID academyId, Instant occurredAt, JsonNode payload) {}
