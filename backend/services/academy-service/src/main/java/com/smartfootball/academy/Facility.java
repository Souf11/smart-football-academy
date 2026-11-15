package com.smartfootball.academy;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "facilities")
class Facility extends AcademyEntity {
    @Column(nullable = false) private UUID branchId;
    @Column(nullable = false, length = 120) private String name;
    @Column(nullable = false, length = 40) private String type;
    @Column(nullable = false) private int capacity;
    @Column(nullable = false) private boolean available;
}
