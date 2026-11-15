package com.smartfootball.player;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "player_documents")
class PlayerDocument extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    @Column(nullable = false, length = 30) private String type;
    @Column(nullable = false, length = 255) private String fileName;
    @Column(nullable = false, length = 500) private String storageKey;
    @Column(nullable = false, length = 100) private String contentType;
    @Column(nullable = false) private long sizeBytes;
    private LocalDate expiresOn;
    @Column(nullable = false, length = 30) private String scanStatus = "PENDING_SCAN";
}
