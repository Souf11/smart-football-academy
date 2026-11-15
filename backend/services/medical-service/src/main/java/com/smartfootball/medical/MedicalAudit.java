package com.smartfootball.medical;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "medical_access_audit")
class MedicalAudit extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    private UUID recordId;
    @Column(nullable = false, length = 255) private String actor;
    @Column(nullable = false, length = 40) private String action;
}
