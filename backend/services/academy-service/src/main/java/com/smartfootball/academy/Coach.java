package com.smartfootball.academy;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "coaches")
class Coach extends AcademyEntity {
    @Column(nullable = false) private UUID branchId;
    @Column(nullable = false, unique = true, length = 255) private String subject;
    @Column(nullable = false, length = 100) private String firstName;
    @Column(nullable = false, length = 100) private String lastName;
    @Column(nullable = false, length = 254) private String email;
    @Column(length = 50) private String qualification;
}
