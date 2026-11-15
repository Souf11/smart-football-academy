package com.smartfootball.training;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "match_fixtures")
class MatchFixture extends com.smartfootball.common.persistence.TenantEntity {
    @Column(nullable = false) UUID teamId;
    @Column(nullable = false, length = 160) String competition;
    @Column(nullable = false, length = 160) String homeTeam;
    @Column(nullable = false, length = 160) String awayTeam;
    @Column(nullable = false, length = 200) String venue;
    @Column(nullable = false) boolean home;
    @Column(nullable = false) Instant startsAt;
    @Column(nullable = false) Instant endsAt;
    @Enumerated(EnumType.STRING) @Column(nullable = false) MatchStatus status = MatchStatus.SCHEDULED;
    @Column(nullable = false) boolean convocationPublished;
    Integer scoreHome;
    Integer scoreAway;
    @Column(length = 32) String formation;
    protected MatchFixture() {}
}

enum MatchStatus { SCHEDULED, COMPLETED, CANCELLED }
