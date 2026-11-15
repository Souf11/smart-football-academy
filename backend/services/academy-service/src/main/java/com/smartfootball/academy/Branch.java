package com.smartfootball.academy;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter @Entity @Table(name = "branches")
class Branch extends AcademyEntity {
    @Column(nullable = false, length = 120) private String name;
    @Column(nullable = false, length = 120) private String city;
    @Column(nullable = false, length = 500) private String address;
}
