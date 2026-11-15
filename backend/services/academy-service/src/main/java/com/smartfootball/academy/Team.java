package com.smartfootball.academy;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "teams")
class Team extends AcademyEntity {
    @Column(nullable = false) private UUID branchId;
    private UUID coachId;
    @Column(nullable = false, length = 120) private String name;
    @Column(nullable = false, length = 20) private String category;
    @Column(nullable = false, length = 20) private String season;
}
