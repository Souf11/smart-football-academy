package com.smartfootball.video;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;
import java.util.List;

public final class VideoDtos {
    private VideoDtos() {}
    public record UploadMetadata(@NotNull UUID teamId, UUID matchId,
                                 @NotBlank @Size(max = 200) String title,
                                 @NotBlank @Size(max = 30) String category,
                                 @jakarta.validation.Valid Calibration calibration) {}
    public record ImagePoint(@DecimalMin("-1") @DecimalMax("2") double x, @DecimalMin("-1") @DecimalMax("2") double y) {}
    /** Four corners of a pitch area, as fractions of the picture: top-left, top-right, bottom-right, bottom-left. */
    public record Calibration(@DecimalMin("0") double atSeconds,
            @NotNull @Pattern(regexp = "FULL|LEFT_HALF|RIGHT_HALF|LEFT_BOX|RIGHT_BOX") String area,
            @DecimalMin("40") @DecimalMax("130") double lengthM, @DecimalMin("25") @DecimalMax("100") double widthM,
            @NotNull @Size(min = 4, max = 4) List<@NotNull @jakarta.validation.Valid ImagePoint> points) {
        @AssertTrue(message = "the four corners must form a convex shape, in order")
        @com.fasterxml.jackson.annotation.JsonIgnore
        public boolean isConvex() {
            if (points == null || points.size() != 4 || points.contains(null)) return true; // reported by the other constraints
            for (int i = 0; i < 4; i++) {
                ImagePoint a = points.get(i), b = points.get((i + 1) % 4), c = points.get((i + 2) % 4);
                if ((b.x() - a.x()) * (c.y() - b.y()) - (b.y() - a.y()) * (c.x() - b.x()) < 1e-4) return false;
            }
            return true;
        }
    }
    public record PresignedUpload(@NotNull @jakarta.validation.Valid UploadMetadata metadata,
            @NotBlank @Pattern(regexp = "video/(mp4|webm|quicktime)") String contentType,
            @Min(1) long sizeBytes) {}
    public record UploadSession(UUID videoId, String method, String url, String contentType, int expiresInSeconds) {}
    public record ResumableSession(UUID videoId, String uploadId, long partSizeBytes, Instant expiresAt) {}
    public record UploadPartUrl(int partNumber, String url, int expiresInSeconds) {}
    public record PartETag(@Min(1) @Max(10000) int partNumber, @NotBlank @Pattern(regexp = "[a-fA-F0-9]{32}(-[0-9]+)?") String etag) {}
    public record CompleteMultipart(@NotEmpty @Size(max = 10000) List<@jakarta.validation.Valid @NotNull PartETag> parts) {}
    public record VideoView(UUID id, UUID teamId, UUID matchId, String title, String category,
                            String contentType, long sizeBytes, Instant createdAt, long version, Calibration calibration) {
        static VideoView from(VideoAsset v) {
            return new VideoView(v.getId(), v.teamId, v.matchId, v.title, v.category,
                    v.contentType, v.sizeBytes, v.getCreatedAt(), v.getVersion(), v.calibration);
        }
    }
    public record JobView(UUID id, UUID videoId, String status, int dispatchAttempts,
                          Instant createdAt, Instant dispatchedAt, Instant completedAt, String error) {
        static JobView from(AnalysisJob j) {
            return new JobView(j.getId(), j.videoId, j.status.name(), j.attempts,
                    j.getCreatedAt(), j.dispatchedAt, j.completedAt,
                    j.status == AnalysisJob.Status.FAILED ? j.lastError : null);
        }
    }
    public record DownloadUrl(String url, int expiresInSeconds) {}
}
