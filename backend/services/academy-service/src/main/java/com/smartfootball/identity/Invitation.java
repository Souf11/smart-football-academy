package com.smartfootball.identity;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import java.time.Instant;

@Entity @Table(name = "account_invitations")
class Invitation extends TenantEntity {
    @Column(nullable = false, length = 254) String email;
    @Column(nullable = false, length = 40) String role;
    @Column(nullable = false, length = 64, unique = true) String tokenHash;
    @Column(nullable = false) Instant expiresAt;
    @Column(nullable = false, columnDefinition = "text") String teamIds;
    @Column(nullable = false, columnDefinition = "text") String playerIds;
    @Column(nullable = false, length = 255) String invitedBy;
    @Column(length = 255) String acceptedBy;
    Instant acceptedAt;
    boolean revoked;
}
