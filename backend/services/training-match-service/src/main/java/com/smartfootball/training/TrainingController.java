package com.smartfootball.training;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import static com.smartfootball.training.TrainingDtos.*;

@RestController
@RequestMapping("/api/v1/trainings")
@Validated
class TrainingController {
    private final TrainingService service;
    TrainingController(TrainingService service) { this.service=service; }
    @GetMapping @PreAuthorize("@access.canAccessTeam(#teamId)")
    Page<SessionView> list(@RequestParam UUID teamId, @RequestParam Instant from, @RequestParam Instant until,
                           @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) { return service.sessions(teamId,from,until,page,size); }
    @GetMapping("/summary") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL') and @access.canAccessTeam(#teamId)")
    TrainingSummary summary(@RequestParam UUID teamId) { return service.summary(teamId); }
    @GetMapping("/{id}") @PreAuthorize("@trainingAccess.session(#id)")
    SessionView get(@PathVariable UUID id) { return service.session(id); }
    @PostMapping @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @access.canAccessTeam(#request.teamId())")
    ResponseEntity<SessionView> create(@Valid @RequestBody SessionRequest request) { SessionView s=service.createSession(request); return ResponseEntity.created(URI.create("/api/v1/trainings/"+s.id())).body(s); }
    @PutMapping("/{id}") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.session(#id)")
    SessionView update(@PathVariable UUID id,@RequestParam @PositiveOrZero long version,@Valid @RequestBody SessionRequest request) { return service.updateSession(id,version,request); }
    @PostMapping("/{id}/status/{status}") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.session(#id)")
    SessionView status(@PathVariable UUID id, @PathVariable SessionStatus status) { return service.setSessionStatus(id,status); }
    @GetMapping("/{id}/drills") @PreAuthorize("@trainingAccess.session(#id)")
    List<DrillView> drills(@PathVariable UUID id) { return service.drills(id); }
    @PostMapping("/{id}/drills") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.session(#id)")
    ResponseEntity<DrillView> drill(@PathVariable UUID id, @Valid @RequestBody DrillRequest request) { DrillView d=service.addDrill(id,request); return ResponseEntity.created(URI.create("/api/v1/trainings/"+id+"/drills/"+d.id())).body(d); }
    @DeleteMapping("/{id}/drills/{drillId}") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.session(#id)")
    ResponseEntity<Void> removeDrill(@PathVariable UUID id,@PathVariable UUID drillId) { service.removeDrill(id,drillId); return ResponseEntity.noContent().build(); }
    @GetMapping("/{id}/attendance") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL') and @trainingAccess.session(#id)")
    List<AttendanceView> attendance(@PathVariable UUID id) { return service.attendance(id); }
    @GetMapping("/{id}/attendance/{playerId}") @PreAuthorize("@access.canAccessPlayer(#playerId) and @trainingAccess.session(#id)")
    AttendanceView playerAttendance(@PathVariable UUID id,@PathVariable UUID playerId) { return service.attendance(id).stream().filter(a->a.playerId().equals(playerId)).findFirst().orElseThrow(()->new com.smartfootball.common.api.NotFoundException("Attendance not recorded")); }
    @PutMapping("/{id}/attendance/{playerId}") @PreAuthorize("hasAnyRole('TECHNICAL_DIRECTOR','COACH') and @trainingAccess.session(#id)")
    AttendanceView attendance(@PathVariable UUID id,@PathVariable UUID playerId,@Valid @RequestBody AttendanceRequest request) { return service.attendance(id,playerId,request); }
}
