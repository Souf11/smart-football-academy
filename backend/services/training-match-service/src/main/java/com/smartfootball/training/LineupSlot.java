package com.smartfootball.training;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "match_lineup", uniqueConstraints = {@UniqueConstraint(columnNames = {"match_id", "player_id"}), @UniqueConstraint(columnNames = {"match_id", "jersey_number"})})
class LineupSlot extends com.smartfootball.common.persistence.TenantEntity {
    @Column(nullable = false) UUID matchId;
    @Column(nullable = false) UUID playerId;
    @Column(nullable = false) int jerseyNumber;
    @Column(nullable = false) double x;
    @Column(nullable = false) double y;
    @Column(nullable = false) boolean goalkeeper;
    @Column(nullable = false) boolean captain;
    protected LineupSlot() {}
}
