package com.smartfootball.player;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "player_consents")
class Consent extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    @Column(nullable = false, length = 30) private String purpose;
    @Column(nullable = false) private boolean granted;
    @Column(nullable = false, length = 255) private String recordedBy;
    @Column(nullable = false) private Instant recordedAt;
    @Column(nullable = false, length = 40) private String policyVersion;
}
