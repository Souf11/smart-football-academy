package com.smartfootball.medical;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "player_availability")
class PlayerAvailability extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    @Column(nullable = false) private UUID teamId;
    @Column(nullable = false, length = 20) private String status;
}
