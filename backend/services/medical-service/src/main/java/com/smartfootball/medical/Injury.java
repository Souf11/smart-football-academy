package com.smartfootball.medical;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "injuries")
class Injury extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    @Column(nullable = false) private UUID teamId;
    @Column(nullable = false) private LocalDate injuredOn;
    private LocalDate expectedReturnOn;
    private LocalDate resolvedOn;
    @Column(nullable = false, length = 20) private String status;
    @Convert(converter = ClinicalTextConverter.class) @Column(nullable = false, columnDefinition = "text") private String diagnosis;
    @Convert(converter = ClinicalTextConverter.class) @Column(columnDefinition = "text") private String treatment;
    @Convert(converter = ClinicalTextConverter.class) @Column(columnDefinition = "text") private String returnProtocol;
    @Column(nullable = false, length = 255) private String recordedBy;
}
