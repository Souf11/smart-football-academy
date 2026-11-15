package com.smartfootball.notification;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import static com.smartfootball.notification.NotificationDtos.*;

@RestController
@RequestMapping("/api/v1/announcements")
class AnnouncementController {
    private final NotificationService service;
    AnnouncementController(NotificationService service) { this.service=service; }
    @PostMapping @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH') and @access.canAccessTeam(#request.teamId())")
    ResponseEntity<AnnouncementView> create(@Valid @RequestBody AnnouncementRequest request) { AnnouncementView a=service.announce(request); return ResponseEntity.created(URI.create("/api/v1/announcements/"+a.id())).body(a); }
    @GetMapping @PreAuthorize("@access.canAccessTeam(#teamId)")
    Page<AnnouncementView> list(@RequestParam UUID teamId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return service.announcements(teamId,page,size); }
    @GetMapping("/{id}") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL','PARENT')")
    AnnouncementView get(@PathVariable UUID id) { return service.announcement(id); }
    @PostMapping("/{id}/retry") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH')")
    AnnouncementView retry(@PathVariable UUID id) { return service.retry(id); }
}
