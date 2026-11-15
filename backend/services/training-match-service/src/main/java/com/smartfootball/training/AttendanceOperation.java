package com.smartfootball.training;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="attendance_operations", uniqueConstraints=@UniqueConstraint(columnNames={"academy_id","operation_id"}))
class AttendanceOperation extends TenantEntity {
    @Column(nullable=false) UUID operationId;
    @Column(nullable=false) UUID sessionId;
    @Column(nullable=false) UUID playerId;
    @Column(nullable=false) long expectedVersion;
    @Column(nullable=false) long resultVersion;
    @Column(nullable=false) java.time.Instant resultUpdatedAt;
    @Enumerated(EnumType.STRING) @Column(nullable=false) AttendanceStatus status;
    @Column(length=500) String note;
    @Column(nullable=false,length=255) String recordedBy;
    protected AttendanceOperation() {}
}
