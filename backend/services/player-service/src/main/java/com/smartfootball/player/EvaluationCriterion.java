package com.smartfootball.player;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter @Entity @Table(name = "evaluation_criteria")
class EvaluationCriterion extends TenantEntity {
    @Column(nullable = false, length = 120) private String name;
    @Column(nullable = false, length = 20) private String domain;
    @Column(nullable = false) private int maximumScore;
    @Column(nullable = false) private boolean active = true;
}
