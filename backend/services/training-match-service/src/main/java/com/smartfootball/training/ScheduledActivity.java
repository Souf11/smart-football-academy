package com.smartfootball.training;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "scheduled_activities")
public class ScheduledActivity {
    @Id
    private UUID id;
    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 16)
    private ActivityType type;
    @Column(name = "team_id", nullable = false)
    private UUID teamId;
    @Column(nullable = false, length = 140)
    private String title;
    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;
    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;
    @Column(nullable = false, length = 160)
    private String location;
    @Column(length = 140)
    private String opponent;

    protected ScheduledActivity() {
    }

    ScheduledActivity(ActivityType type, ScheduleRequest request) {
        this.id = UUID.randomUUID();
        this.type = type;
        this.teamId = request.teamId();
        update(request);
    }

    void update(ScheduleRequest request) {
        this.title = request.title().trim();
        this.startsAt = request.startsAt();
        this.durationMinutes = request.durationMinutes();
        this.location = request.location().trim();
        this.opponent = type == ActivityType.MATCH ? request.opponent().trim() : null;
    }

    UUID id() { return id; }
    UUID teamId() { return teamId; }
    String title() { return title; }
    Instant startsAt() { return startsAt; }
    int durationMinutes() { return durationMinutes; }
    String location() { return location; }
    String opponent() { return opponent; }
}
