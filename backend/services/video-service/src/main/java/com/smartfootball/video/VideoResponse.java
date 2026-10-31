package com.smartfootball.video;

import java.time.Instant;
import java.util.UUID;

public record VideoResponse(UUID id, UUID teamId, String title, String objectKey, Instant createdAt) {
    static VideoResponse from(VideoMetadata video) {
        return new VideoResponse(video.id, video.teamId, video.title, video.objectKey, video.createdAt);
    }
}
