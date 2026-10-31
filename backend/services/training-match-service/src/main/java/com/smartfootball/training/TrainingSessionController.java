package com.smartfootball.training;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/training-sessions")
public class TrainingSessionController {
    private final ScheduleService schedules;

    public TrainingSessionController(ScheduleService schedules) { this.schedules = schedules; }

    @GetMapping
    public PageResponse<ScheduleResponse> list(@RequestParam(required = false) UUID teamId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal Jwt jwt) {
        return schedules.list(ActivityType.TRAINING, teamId, page, size, jwt);
    }

    @GetMapping("/{id}")
    public ScheduleResponse get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return schedules.get(ActivityType.TRAINING, id, jwt);
    }

    @PostMapping
    public ResponseEntity<ScheduleResponse> create(@Valid @RequestBody ScheduleRequest request,
                                                  @AuthenticationPrincipal Jwt jwt) {
        var result = schedules.create(ActivityType.TRAINING, request, jwt);
        return ResponseEntity.created(URI.create("/api/v1/training-sessions/" + result.id())).body(result);
    }

    @PutMapping("/{id}")
    public ScheduleResponse update(@PathVariable UUID id, @Valid @RequestBody ScheduleRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        return schedules.update(ActivityType.TRAINING, id, request, jwt);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        schedules.delete(ActivityType.TRAINING, id, jwt);
        return ResponseEntity.noContent().build();
    }
}
