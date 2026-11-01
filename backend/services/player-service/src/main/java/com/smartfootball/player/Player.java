package com.smartfootball.player;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "players")
class Player {
    @Id
    UUID id;
    @Column(name = "team_id", nullable = false)
    UUID teamId;
    @Column(name = "first_name", nullable = false, length = 80)
    String firstName;
    @Column(name = "last_name", nullable = false, length = 80)
    String lastName;
    @Column(name = "date_of_birth", nullable = false)
    LocalDate dateOfBirth;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    Position position;
    @Enumerated(EnumType.STRING)
    @Column(name = "dominant_foot", nullable = false, length = 5)
    DominantFoot dominantFoot;
    @Column(nullable = false)
    boolean archived;

    protected Player() {}

    Player(PlayerRequest request) {
        id = UUID.randomUUID();
        teamId = request.teamId();
        update(request);
    }

    void update(PlayerRequest request) {
        firstName = request.firstName().strip();
        lastName = request.lastName().strip();
        dateOfBirth = request.dateOfBirth();
        position = request.position();
        dominantFoot = request.dominantFoot();
    }

    PlayerResponse response() {
        return new PlayerResponse(id, teamId, firstName, lastName, dateOfBirth, position, dominantFoot, archived);
    }
}
