package com.smartfootball.video;

import jakarta.persistence.*;
import com.smartfootball.common.persistence.TenantEntity;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "video_asset")
class VideoAsset extends TenantEntity {
    enum State { UPLOADING, READY, DELETED }
    @Column(nullable = false) UUID teamId;
    UUID matchId;
    @Column(nullable = false, length = 200) String title;
    @Column(nullable = false, length = 30) String category;
    @Column(nullable = false, unique = true) String objectKey;
    @Column(nullable = false, length = 100) String contentType;
    @Column(nullable = false) long sizeBytes;
    @Column(nullable = false) String uploadedBy;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) State state;
    @Column(nullable = false) Instant expiresAt;
    @Column(length = 1000) String multipartUploadId;
    @Convert(converter = CalibrationConverter.class) @Column(name = "calibration_json", length = 2000) VideoDtos.Calibration calibration;
    protected VideoAsset() {}
}
