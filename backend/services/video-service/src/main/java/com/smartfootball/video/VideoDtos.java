package com.smartfootball.video;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;
import java.util.List;

public final class VideoDtos {
    private VideoDtos() {}
    public record UploadMetadata(@NotNull UUID teamId, UUID matchId,
                                 @NotBlank @Size(max = 200) String title,
                                 @NotBlank @Size(max = 30) String category) {}
    public record PresignedUpload(@NotNull @jakarta.validation.Valid UploadMetadata metadata,
            @NotBlank @Pattern(regexp = "video/(mp4|webm|quicktime)") String contentType,
            @Min(1) long sizeBytes) {}
    public record UploadSession(UUID videoId, String method, String url, String contentType, int expiresInSeconds) {}
    public record ResumableSession(UUID videoId, String uploadId, long partSizeBytes, Instant expiresAt) {}
    public record UploadPartUrl(int partNumber, String url, int expiresInSeconds) {}
    public record PartETag(@Min(1) @Max(10000) int partNumber, @NotBlank @Pattern(regexp = "[a-fA-F0-9]{32}(-[0-9]+)?") String etag) {}
    public record CompleteMultipart(@NotEmpty @Size(max = 10000) List<@jakarta.validation.Valid @NotNull PartETag> parts) {}
    public record VideoView(UUID id, UUID teamId, UUID matchId, String title, String category,
                            String contentType, long sizeBytes, Instant createdAt, long version) {
        static VideoView from(VideoAsset v) {
            return new VideoView(v.getId(), v.teamId, v.matchId, v.title, v.category,
                    v.contentType, v.sizeBytes, v.getCreatedAt(), v.getVersion());
        }
    }
    public record JobView(UUID id, UUID videoId, String status, int dispatchAttempts,
                          Instant createdAt, Instant dispatchedAt, Instant completedAt) {
        static JobView from(AnalysisJob j) {
            return new JobView(j.getId(), j.videoId, j.status.name(), j.attempts,
                    j.getCreatedAt(), j.dispatchedAt, j.completedAt);
        }
    }
    public record DownloadUrl(String url, int expiresInSeconds) {}
}
