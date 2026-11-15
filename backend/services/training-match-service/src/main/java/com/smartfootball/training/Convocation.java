package com.smartfootball.training;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "match_convocations", uniqueConstraints = @UniqueConstraint(columnNames = {"match_id", "player_id"}))
class Convocation extends com.smartfootball.common.persistence.TenantEntity {
    @Column(nullable = false) UUID matchId;
    @Column(nullable = false) UUID playerId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) ConvocationStatus status = ConvocationStatus.PENDING;
    protected Convocation() {}
}

enum ConvocationStatus { PENDING, CONFIRMED, UNAVAILABLE }
