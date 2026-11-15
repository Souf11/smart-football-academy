package com.smartfootball.administration;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity @Table(name = "academy_seasons", uniqueConstraints = @UniqueConstraint(columnNames = {"academy_id", "name"}))
class Season extends TenantEntity {
    @Column(nullable = false, length = 40) String name;
    @Column(nullable = false) LocalDate startsOn;
    @Column(nullable = false) LocalDate endsOn;
    boolean active;
}
