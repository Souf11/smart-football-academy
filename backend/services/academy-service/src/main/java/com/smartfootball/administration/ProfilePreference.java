package com.smartfootball.administration;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;

@Entity @Table(name = "profile_preferences", uniqueConstraints = @UniqueConstraint(columnNames = {"academy_id", "subject"}))
class ProfilePreference extends TenantEntity {
    @Column(nullable = false, length = 255) String subject;
    @Column(nullable = false, length = 100) String firstName;
    @Column(nullable = false, length = 100) String lastName;
    @Column(nullable = false, length = 5) String language;
}
