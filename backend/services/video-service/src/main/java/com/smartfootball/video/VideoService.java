package com.smartfootball.video;

import com.smartfootball.common.api.*;
import com.smartfootball.common.security.AccessControl;
import com.smartfootball.common.tenant.TenantContext;
import com.smartfootball.common.messaging.EventPublisher;
import java.io.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class VideoService {
    static final long PART_SIZE = 16L * 1024 * 1024;
    private final VideoRepository videos;
    private final AnalysisJobRepository jobs;
    private final VideoStorage storage;
    private final AccessControl access;
    private final long maxBytes;
    private final PlayerConsentClient consent;
    private final EventPublisher events;
    private final RetentionPolicyService retentionPolicy;
    @Value("${sfa.storage.download-enabled:false}") private boolean downloadEnabled;
    public VideoService(VideoRepository videos, AnalysisJobRepository jobs, VideoStorage storage,
                        AccessControl access, @Value("${sfa.storage.max-video-bytes:1073741824}") long maxBytes,
                        PlayerConsentClient consent, EventPublisher events,
                        RetentionPolicyService retentionPolicy) {
        this.videos = videos; this.jobs = jobs; this.storage = storage; this.access = access; this.maxBytes = maxBytes;
        this.consent = consent; this.events = events; this.retentionPolicy = retentionPolicy;
    }
    @Transactional
    public VideoDtos.VideoView upload(VideoDtos.UploadMetadata metadata, MultipartFile file) {
        consent.requireConsent(metadata.teamId());
        if (file.isEmpty() || file.getSize() > maxBytes) {
            throw new ResponseStatusException(PAYLOAD_TOO_LARGE, "Video must be nonempty and within the upload size limit");
        }
        String type = file.getContentType();
        if (!Set.of("video/mp4", "video/webm", "video/quicktime").contains(type == null ? "" : type)) {
            throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE, "Supported media: MP4, WebM, QuickTime");
        }
        VideoAsset asset = new VideoAsset();
        asset.teamId = metadata.teamId(); asset.matchId = metadata.matchId();
        asset.title = metadata.title().trim(); asset.category = metadata.category().trim(); asset.calibration = metadata.calibration();
        asset.objectKey = TenantContext.requireAcademyId() + "/" + asset.teamId + "/" + asset.getId();
        asset.contentType = type; asset.sizeBytes = file.getSize();
        asset.uploadedBy = access.subject();
        asset.state = VideoAsset.State.READY; asset.expiresAt = Instant.now().plusSeconds(retentionPolicy.days() * 86400L);
        try (InputStream raw = file.getInputStream(); BufferedInputStream input = new BufferedInputStream(raw)) {
            input.mark(32);
            byte[] header = input.readNBytes(12);
            input.reset();
            validateSignature(header, type);
            storage.put(asset.objectKey, input, asset.sizeBytes, type);
        } catch (IOException ex) { throw new ResponseStatusException(BAD_REQUEST, "Unable to read uploaded video", ex); }
        videos.save(asset);
        audit("video.uploaded", asset);
        enqueue(asset);
        return VideoDtos.VideoView.from(asset);
    }
    @Transactional
    public VideoDtos.UploadSession initiate(VideoDtos.PresignedUpload upload) {
        consent.requireConsent(upload.metadata().teamId());
        if (upload.sizeBytes() > maxBytes) throw new ResponseStatusException(PAYLOAD_TOO_LARGE, "Video exceeds the upload size limit");
        VideoAsset asset = new VideoAsset(); asset.teamId = upload.metadata().teamId(); asset.matchId = upload.metadata().matchId();
        asset.title = upload.metadata().title().trim(); asset.category = upload.metadata().category().trim(); asset.calibration = upload.metadata().calibration();
        asset.contentType = upload.contentType(); asset.sizeBytes = upload.sizeBytes(); asset.uploadedBy = access.subject();
        asset.objectKey = TenantContext.requireAcademyId() + "/" + asset.teamId + "/" + asset.getId();
        asset.state = VideoAsset.State.UPLOADING; asset.expiresAt = Instant.now().plusSeconds(1800);
        videos.save(asset);
        audit("video.upload.initiated", asset);
        return new VideoDtos.UploadSession(asset.getId(), "PUT", storage.uploadUrl(asset.objectKey, asset.contentType), asset.contentType, 900);
    }
    @Transactional
    public VideoDtos.ResumableSession initiateMultipart(VideoDtos.PresignedUpload upload) {
        consent.requireConsent(upload.metadata().teamId());
        if (upload.sizeBytes() > maxBytes) throw new ResponseStatusException(PAYLOAD_TOO_LARGE, "Video exceeds the upload size limit");
        VideoAsset asset = new VideoAsset(); asset.teamId = upload.metadata().teamId(); asset.matchId = upload.metadata().matchId();
        asset.title = upload.metadata().title().trim(); asset.category = upload.metadata().category().trim(); asset.calibration = upload.metadata().calibration();
        asset.contentType = upload.contentType(); asset.sizeBytes = upload.sizeBytes(); asset.uploadedBy = access.subject();
        asset.objectKey = TenantContext.requireAcademyId() + "/" + asset.teamId + "/" + asset.getId();
        asset.state = VideoAsset.State.UPLOADING;
        asset.expiresAt = Instant.now().plus(Duration.ofDays(7));
        asset.multipartUploadId = storage.startMultipart(asset.objectKey, asset.contentType);
        videos.save(asset); audit("video.upload.initiated", asset);
        return new VideoDtos.ResumableSession(asset.getId(), asset.multipartUploadId, PART_SIZE, asset.expiresAt);
    }
    @Transactional(readOnly = true)
    public VideoDtos.ResumableSession uploadSession(UUID id) {
        VideoAsset asset = requireVideo(id); requireMultipart(asset);
        return new VideoDtos.ResumableSession(asset.getId(), asset.multipartUploadId, PART_SIZE, asset.expiresAt);
    }
    @Transactional(readOnly = true)
    public VideoDtos.UploadPartUrl part(UUID id, int partNumber) {
        VideoAsset asset = requireVideo(id); requireMultipart(asset);
        int partCount = (int) ((asset.sizeBytes + PART_SIZE - 1) / PART_SIZE);
        if (partNumber < 1 || partNumber > partCount) throw new ResponseStatusException(BAD_REQUEST, "Invalid upload part number");
        return new VideoDtos.UploadPartUrl(partNumber, storage.partUploadUrl(asset.objectKey, asset.multipartUploadId, partNumber), 900);
    }
    @Transactional
    public VideoDtos.VideoView completeMultipart(UUID id, VideoDtos.CompleteMultipart completion) {
        VideoAsset asset = videos.lockById(id).orElseThrow(() -> new NotFoundException("Video not found"));
        consent.requireConsent(asset.teamId);
        if (asset.state == VideoAsset.State.READY) return VideoDtos.VideoView.from(asset);
        requireMultipart(asset);
        var parts = completion.parts().stream().sorted(Comparator.comparingInt(VideoDtos.PartETag::partNumber)).toList();
        int expected = (int) ((asset.sizeBytes + PART_SIZE - 1) / PART_SIZE);
        if (parts.size() != expected) throw new ResponseStatusException(BAD_REQUEST, "Every upload part must have an ETag");
        for (int i = 0; i < parts.size(); i++) if (parts.get(i).partNumber() != i + 1)
            throw new ResponseStatusException(BAD_REQUEST, "Upload parts must be unique and contiguous");
        storage.completeMultipart(asset.objectKey, asset.multipartUploadId, parts);
        return complete(id);
    }
    @Transactional
    public void abort(UUID id) {
        VideoAsset asset = requireVideo(id); requireMultipart(asset);
        storage.abortMultipart(asset.objectKey, asset.multipartUploadId); asset.state = VideoAsset.State.DELETED;
        audit("video.upload.aborted", asset);
    }
    @Transactional
    public VideoDtos.VideoView complete(UUID id) {
        VideoAsset asset = videos.lockById(id).orElseThrow(() -> new NotFoundException("Video not found"));
        consent.requireConsent(asset.teamId);
        if (asset.state == VideoAsset.State.READY) return VideoDtos.VideoView.from(asset);
        if (asset.state != VideoAsset.State.UPLOADING || asset.expiresAt.isBefore(Instant.now()))
            throw new ConflictException("Upload session has expired");
        storage.verify(asset.objectKey, asset.sizeBytes, asset.contentType);
        asset.state = VideoAsset.State.READY; asset.expiresAt = Instant.now().plusSeconds(retentionPolicy.days() * 86400L);
        audit("video.uploaded", asset);
        enqueue(asset);
        videos.flush(); return VideoDtos.VideoView.from(asset);
    }
    @Transactional(readOnly = true)
    public Page<VideoDtos.VideoView> list(UUID teamId, Pageable pageable) {
        return videos.findByTeamIdAndState(teamId, VideoAsset.State.READY, pageable).map(VideoDtos.VideoView::from);
    }
    @Transactional
    public VideoDtos.VideoView get(UUID id) {
        VideoAsset video = requireVideo(id); audit("video.metadata.accessed", video); return VideoDtos.VideoView.from(video);
    }
    @Transactional
    public VideoDtos.DownloadUrl download(UUID id) {
        if (!downloadEnabled) throw new ResponseStatusException(FORBIDDEN, "Video downloads are disabled by academy policy");
        return playback(id);
    }
    @Transactional
    public VideoDtos.DownloadUrl playback(UUID id) {
        VideoAsset asset = requireVideo(id); requireReady(asset); consent.requireConsent(asset.teamId);
        audit("video.accessed", asset);
        return new VideoDtos.DownloadUrl(storage.downloadUrl(asset.objectKey), 300);
    }
    @Transactional
    public VideoDtos.VideoView calibrate(UUID id, VideoDtos.Calibration calibration) {
        VideoAsset asset = videos.lockById(id).orElseThrow(() -> new NotFoundException("Video not found"));
        requireReady(asset);
        asset.calibration = calibration;
        audit("video.calibrated", asset);
        videos.flush(); return VideoDtos.VideoView.from(asset);
    }
    @Transactional
    public VideoDtos.JobView requestAnalysis(UUID videoId) {
        VideoAsset video = videos.lockById(videoId).orElseThrow(() -> new NotFoundException("Video not found"));
        requireReady(video); consent.requireConsent(video.teamId);
        if (jobs.existsByVideoIdAndStatusIn(videoId, List.of(AnalysisJob.Status.QUEUED, AnalysisJob.Status.DISPATCHED))) {
            throw new ConflictException("An analysis is already pending for this video");
        }
        return VideoDtos.JobView.from(enqueue(video));
    }
    private AnalysisJob enqueue(VideoAsset video) {
        AnalysisJob job = new AnalysisJob(); job.videoId = video.getId();
        job.teamId = video.teamId; job.status = AnalysisJob.Status.QUEUED;
        job.nextAttemptAt = Instant.now();
        return jobs.save(job);
    }
    @Transactional
    public void delete(UUID id) {
        VideoAsset asset = requireVideo(id);
        storage.delete(asset.objectKey); asset.state = VideoAsset.State.DELETED;
        audit("video.deleted", asset);
    }
    @Transactional(readOnly = true)
    public Page<VideoDtos.JobView> jobs(UUID videoId, Pageable pageable) {
        requireVideo(videoId); return jobs.findByVideoId(videoId, pageable).map(VideoDtos.JobView::from);
    }
    @Transactional(readOnly = true)
    public VideoDtos.JobView job(UUID id) {
        return VideoDtos.JobView.from(jobs.findById(id).orElseThrow(() -> new NotFoundException("Analysis job not found")));
    }
    private VideoAsset requireVideo(UUID id) {
        return videos.findById(id).orElseThrow(() -> new NotFoundException("Video not found"));
    }
    private void requireReady(VideoAsset asset) {
        if (asset.state != VideoAsset.State.READY || asset.getCreatedAt().plusSeconds(retentionPolicy.days() * 86400L).isBefore(Instant.now()))
            throw new ConflictException("Video is unavailable or its retention period has expired");
    }
    private void requireMultipart(VideoAsset asset) {
        if (asset.state != VideoAsset.State.UPLOADING || asset.multipartUploadId == null || asset.expiresAt.isBefore(Instant.now()))
            throw new ConflictException("Resumable upload is unavailable or expired");
    }
    private void audit(String type, VideoAsset asset) {
        events.publish(type, Map.of("videoId", asset.getId(), "teamId", asset.teamId, "subject", access.subject()));
    }
    static void validateSignature(byte[] header, String type) {
        boolean webm = header.length >= 4 && (header[0] & 255) == 0x1a && (header[1] & 255) == 0x45
                && (header[2] & 255) == 0xdf && (header[3] & 255) == 0xa3;
        boolean mp4 = header.length >= 12 && header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p';
        if (!(type.equals("video/webm") ? webm : mp4))
            throw new ResponseStatusException(UNSUPPORTED_MEDIA_TYPE, "Video signature does not match the content type");
    }
}
