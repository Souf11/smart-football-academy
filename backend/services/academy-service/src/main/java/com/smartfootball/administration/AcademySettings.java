package com.smartfootball.administration;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import java.util.UUID;

@Entity @Table(name = "academy_settings", uniqueConstraints = @UniqueConstraint(columnNames = "academy_id"))
class AcademySettings extends TenantEntity {
    @Column(nullable = false, length = 120) String name;
    @Column(nullable = false, length = 50) String timezone = "Africa/Casablanca";
    @Column(nullable = false, length = 5) String language = "fr";
    @Column(nullable = false) int rawVideoRetentionDays = 365;
    UUID currentSeasonId;
}
