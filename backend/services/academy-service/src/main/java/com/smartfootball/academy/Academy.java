package com.smartfootball.academy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "academies")
class Academy {
    @Id
    UUID id;
    @Column(nullable = false, length = 120)
    String name;
    @Column(nullable = false, length = 100)
    String city;
    @Column(nullable = false)
    boolean archived;

    protected Academy() {}

    Academy(AcademyRequest request) {
        id = UUID.randomUUID();
        update(request);
    }

    void update(AcademyRequest request) {
        name = request.name().strip();
        city = request.city().strip();
    }

    AcademyResponse response() {
        return new AcademyResponse(id, name, city, archived);
    }
}
