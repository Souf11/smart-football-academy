package com.smartfootball.player;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "physical_measurements")
class PhysicalMeasurement extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    @Column(nullable = false) private LocalDate measuredOn;
    @Column(precision = 6, scale = 2) private BigDecimal heightCm;
    @Column(precision = 6, scale = 2) private BigDecimal weightKg;
    @Column(precision = 6, scale = 2) private BigDecimal sprint30mSeconds;
    @Column(precision = 8, scale = 2) private BigDecimal yoYoMeters;
    @Column(precision = 6, scale = 2) private BigDecimal verticalJumpCm;
    @Column(nullable = false, length = 255) private String recordedBy;
}
