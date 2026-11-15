package com.smartfootball.player;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "guardians")
class Guardian extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    @Column(nullable = false, length = 255) private String subject;
    @Column(nullable = false, length = 200) private String name;
    @Column(nullable = false, length = 30) private String relationship;
    @Column(nullable = false, length = 254) private String email;
    @Column(nullable = false, length = 30) private String phone;
}
