package com.smartfootball.training;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "training_attendance", uniqueConstraints = @UniqueConstraint(columnNames = {"session_id", "player_id"}))
class Attendance extends com.smartfootball.common.persistence.TenantEntity {
    @Column(nullable = false) UUID sessionId;
    @Column(nullable = false) UUID playerId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) AttendanceStatus status;
    @Column(length = 500) String note;
    @Column(nullable = false, length = 255) String recordedBy;
    protected Attendance() {}
}

enum AttendanceStatus { PRESENT, ABSENT, LATE, INJURED }
