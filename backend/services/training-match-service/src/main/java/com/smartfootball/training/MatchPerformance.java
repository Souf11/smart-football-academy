package com.smartfootball.training;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="match_performances",uniqueConstraints=@UniqueConstraint(columnNames={"match_id","player_id"}))
class MatchPerformance extends TenantEntity {
    @Column(nullable=false) UUID matchId;
    @Column(nullable=false) UUID playerId;
    @Column(nullable=false) int goals;
    @Column(nullable=false) int minutesPlayed;
    protected MatchPerformance() {}
}
