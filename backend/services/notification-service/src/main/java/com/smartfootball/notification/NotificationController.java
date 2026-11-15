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
@RequestMapping("/api/v1/notifications")
@PreAuthorize("isAuthenticated()")
class NotificationController {
    private final NotificationService service;
    NotificationController(NotificationService service) { this.service=service; }
    @GetMapping Page<InboxView> inbox(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return service.inbox(page,size); }
    @GetMapping("/unread") UnreadView unread() { return new UnreadView(service.unread()); }
    @PutMapping("/{id}/read") InboxView read(@PathVariable UUID id) { return service.read(id); }
    @GetMapping("/preferences") ContactView preferences() { return service.contact(); }
    @PutMapping("/preferences") ContactView preferences(@Valid @RequestBody PreferencesRequest request) { return service.register(request); }
    @GetMapping("/contacts") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL','PARENT') and @access.canAccessTeam(#teamId)")
    java.util.List<ContactSummary> contacts(@RequestParam UUID teamId) { return service.directory(teamId); }
    @PostMapping("/messages") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL','PARENT')")
    ResponseEntity<AnnouncementView> message(@Valid @RequestBody MessageRequest request) { AnnouncementView v=service.message(request); return ResponseEntity.created(URI.create("/api/v1/announcements/"+v.id())).body(v); }
}
