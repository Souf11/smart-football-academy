package com.smartfootball.training;

import java.time.Instant;
import java.util.UUID;

public record ScheduleResponse(UUID id, UUID teamId, String title, Instant startsAt,
                               int durationMinutes, String location, String opponent) {
    static ScheduleResponse from(ScheduledActivity activity) {
        return new ScheduleResponse(activity.id(), activity.teamId(), activity.title(), activity.startsAt(),
                activity.durationMinutes(), activity.location(), activity.opponent());
    }
}
