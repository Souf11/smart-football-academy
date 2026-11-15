package com.smartfootball.player;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import java.util.UUID;

/** Additional teams; the existing player.teamId remains the primary team. */
@Getter @Setter @Entity @Table(name = "player_team_memberships")
class PlayerTeamMembership extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    @Column(nullable = false) private UUID teamId;
}
