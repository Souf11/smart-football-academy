package com.smartfootball.analytics;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/api/v1/analytics")
public class PerformanceController {
    private final PerformanceService service;
    public PerformanceController(PerformanceService service) { this.service = service; }
    @GetMapping("/thresholds/{category}") @PreAuthorize("@access.isStaff()")
    public PerformanceService.ThresholdView threshold(@PathVariable @Pattern(regexp = "U(9|1[0-9])") String category) {
        return service.threshold(category);
    }
    @PutMapping("/thresholds/{category}") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR')")
    public PerformanceService.ThresholdView update(@PathVariable @Pattern(regexp = "U(9|1[0-9])") String category,
                                                   @RequestBody @Valid PerformanceService.ThresholdInput input) {
        return service.update(category, input);
    }
    @GetMapping("/players/{playerId}/progression") @PreAuthorize("@analyticsAccess.player(#playerId)")
    public Page<PerformanceService.ProgressionPoint> progression(@PathVariable UUID playerId,
            @PageableDefault(size = 20, sort = "run.completedAt") Pageable page) { return service.progression(playerId, page); }
    @GetMapping("/teams/{teamId}/similarity") @PreAuthorize("@analyticsAccess.team(#teamId)")
    public List<PerformanceService.SimilarPlayer> similarity(@PathVariable UUID teamId, @RequestParam UUID playerId,
            @RequestParam(defaultValue = "10") @Min(1) @Max(20) int limit) { return service.similar(teamId, playerId, limit); }
}
