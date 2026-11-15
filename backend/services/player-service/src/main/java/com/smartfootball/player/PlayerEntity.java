package com.smartfootball.player;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "players")
class PlayerEntity extends TenantEntity {
    @Column(nullable = false, length = 100) private String firstName;
    @Column(nullable = false, length = 100) private String lastName;
    @Column(nullable = false) private LocalDate birthDate;
    @Column(length = 255) private String subject;
    private UUID teamId;
    @Column(nullable = false, length = 20) private String category;
    @Column(nullable = false) private int jerseyNumber;
    @Column(nullable = false, length = 20) private String position;
    @Column(nullable = false, length = 10) private String foot;
    @Column(nullable = false, length = 30) private String dossierStatus = "documents_manquants";
    @Column(nullable = false, length = 30) private String enrollmentStatus = "PENDING";
    @Column(nullable = false) private boolean adminApproved;
    @Column(nullable = false) private boolean feePaid;
    @Column(length = 500) private String photoKey;
}
