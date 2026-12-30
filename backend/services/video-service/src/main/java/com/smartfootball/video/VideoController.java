package com.smartfootball.video;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/videos")
public class VideoController {
    private final VideoService service;
    public VideoController(VideoService service) { this.service = service; }
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH','ANALYST') and @videoAccess.team(#metadata.teamId())")
    public ResponseEntity<VideoDtos.VideoView> upload(@RequestPart("metadata") @Valid VideoDtos.UploadMetadata metadata,
                                                     @RequestPart("file") MultipartFile file) {
        var video = service.upload(metadata, file);
        return ResponseEntity.created(URI.create("/api/v1/videos/" + video.id())).body(video);
    }
    @PostMapping("/uploads") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH','ANALYST') and @videoAccess.team(#upload.metadata().teamId())")
    public ResponseEntity<VideoDtos.UploadSession> initiate(@RequestBody @Valid VideoDtos.PresignedUpload upload) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.initiate(upload));
    }
    @PostMapping("/multipart-uploads")
    @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH','ANALYST') and @videoAccess.team(#upload.metadata().teamId())")
    public ResponseEntity<VideoDtos.ResumableSession> initiateMultipart(@RequestBody @Valid VideoDtos.PresignedUpload upload) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.initiateMultipart(upload));
    }
    @GetMapping("/{id}/upload-session") @PreAuthorize("@videoAccess.video(#id)")
    public VideoDtos.ResumableSession uploadSession(@PathVariable UUID id) { return service.uploadSession(id); }
    @GetMapping("/{id}/parts/{partNumber}")
    @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH','ANALYST') and @videoAccess.video(#id)")
    public VideoDtos.UploadPartUrl part(@PathVariable UUID id, @PathVariable int partNumber) { return service.part(id, partNumber); }
    @PostMapping("/{id}/complete-multipart")
    @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH','ANALYST') and @videoAccess.video(#id)")
    public VideoDtos.VideoView completeMultipart(@PathVariable UUID id, @RequestBody @Valid VideoDtos.CompleteMultipart completion) {
        return service.completeMultipart(id, completion);
    }
    @DeleteMapping("/{id}/upload-session")
    @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH','ANALYST') and @videoAccess.video(#id)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void abort(@PathVariable UUID id) { service.abort(id); }
    @PostMapping("/{id}/complete") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH','ANALYST') and @videoAccess.video(#id)")
    public VideoDtos.VideoView complete(@PathVariable UUID id) { return service.complete(id); }
    @DeleteMapping("/{id}") @PreAuthorize("hasRole('TECHNICAL_DIRECTOR') and @videoAccess.video(#id)")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) { service.delete(id); }
    @GetMapping @PreAuthorize("@videoAccess.team(#teamId)")
    public Page<VideoDtos.VideoView> list(@RequestParam UUID teamId,
                                         @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.list(teamId, pageable);
    }
    @GetMapping("/{id}") @PreAuthorize("@videoAccess.video(#id)")
    public VideoDtos.VideoView get(@PathVariable UUID id) { return service.get(id); }
    @GetMapping("/{id}/download") @PreAuthorize("@videoAccess.video(#id)")
    public VideoDtos.DownloadUrl download(@PathVariable UUID id) { return service.download(id); }
    @GetMapping("/{id}/playback") @PreAuthorize("@videoAccess.video(#id)")
    public VideoDtos.DownloadUrl playback(@PathVariable UUID id) { return service.playback(id); }
    @PutMapping("/{id}/calibration") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH','ANALYST') and @videoAccess.video(#id)")
    public VideoDtos.VideoView calibrate(@PathVariable UUID id, @RequestBody @Valid VideoDtos.Calibration calibration) {
        return service.calibrate(id, calibration);
    }
    @PostMapping("/{id}/analysis") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH','ANALYST') and @videoAccess.video(#id)")
    public ResponseEntity<VideoDtos.JobView> analyze(@PathVariable UUID id) {
        var job = service.requestAnalysis(id);
        return ResponseEntity.accepted().location(URI.create("/api/v1/videos/jobs/" + job.id())).body(job);
    }
    @GetMapping("/{id}/jobs") @PreAuthorize("@videoAccess.video(#id)")
    public Page<VideoDtos.JobView> jobs(@PathVariable UUID id,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.jobs(id, pageable);
    }
    @GetMapping("/jobs/{id}") @PreAuthorize("@videoAccess.job(#id)")
    public VideoDtos.JobView job(@PathVariable UUID id) { return service.job(id); }
}
