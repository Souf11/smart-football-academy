package com.smartfootball.video;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "videos")
class VideoMetadata {
    @Id
    UUID id;
    @Column(nullable = false)
    UUID teamId;
    @Column(nullable = false, length = 200)
    String title;
    @Column(nullable = false, length = 1024)
    String objectKey;
    @Column(nullable = false)
    Instant createdAt;

    protected VideoMetadata() { }

    VideoMetadata(CreateVideoRequest request) {
        id = UUID.randomUUID();
        teamId = request.teamId();
        title = request.title().trim();
        objectKey = request.objectKey().trim();
        createdAt = Instant.now();
    }
}
