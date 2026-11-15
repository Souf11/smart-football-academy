package com.smartfootball.player;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "player_evaluations")
class PlayerEvaluation extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    @Column(nullable = false) private UUID criterionId;
    private UUID sessionId;
    private UUID matchId;
    @Column(nullable = false) private LocalDate evaluatedOn;
    @Column(nullable = false) private int score;
    @Column(length = 2000) private String comments;
    @Column(nullable = false, length = 255) private String recordedBy;
    @Column(length = 255) private String validatedBy;
}
