package com.smartfootball.academy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "teams")
class Team {
    @Id
    UUID id;
    @Column(name = "academy_id", nullable = false)
    UUID academyId;
    @Column(nullable = false, length = 100)
    String name;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    TeamCategory category;
    @Column(nullable = false, length = 9)
    String season;
    @Column(nullable = false)
    boolean archived;

    protected Team() {}

    Team(TeamRequest request) {
        id = UUID.randomUUID();
        academyId = request.academyId();
        update(request);
    }

    void update(TeamRequest request) {
        name = request.name().strip();
        category = request.category();
        season = request.season();
    }

    TeamResponse response() {
        return new TeamResponse(id, academyId, name, category, season, archived);
    }
}
