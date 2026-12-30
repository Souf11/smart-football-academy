package com.smartfootball.analytics;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {
    private final AnalyticsService service;
    public AnalyticsController(AnalyticsService service) { this.service = service; }
    @GetMapping("/reports") @PreAuthorize("@analyticsAccess.team(#teamId)")
    public Page<AnalyticsDtos.ReportView> reports(@RequestParam UUID teamId,
            @PageableDefault(size = 20, sort = {"run.completedAt", "id"}, direction = Sort.Direction.DESC) Pageable page) {
        return service.listTeam(teamId, page);
    }
    @GetMapping("/players/{playerId}/reports") @PreAuthorize("@analyticsAccess.player(#playerId)")
    public Page<AnalyticsDtos.ReportView> player(@PathVariable UUID playerId,
            @PageableDefault(size = 20, sort = {"run.completedAt", "id"}, direction = Sort.Direction.DESC) Pageable page) {
        return service.listPlayer(playerId, page);
    }
    @GetMapping("/reports/{id}") @PreAuthorize("@analyticsAccess.report(#id)")
    public AnalyticsDtos.ReportView report(@PathVariable UUID id) { return service.get(id); }
    @PostMapping("/reports/{id}/review") @PreAuthorize("@analyticsAccess.review(#id)")
    public AnalyticsDtos.ReportView review(@PathVariable UUID id, @RequestBody @Valid AnalyticsDtos.Review review) {
        return service.review(id, review);
    }
    @PutMapping("/reports/{id}/identification") @PreAuthorize("@analyticsAccess.review(#id)")
    public AnalyticsDtos.ReportView identify(@PathVariable UUID id, @RequestBody @Valid AnalyticsDtos.Identification identification) {
        return service.identify(id, identification);
    }
    @GetMapping("/jobs/{jobId}/tracks") @PreAuthorize("@analyticsAccess.job(#jobId)")
    public java.util.List<AnalyticsDtos.PlayerTrack> tracks(@PathVariable UUID jobId) { return service.tracks(jobId); }
    @GetMapping("/dashboard") @PreAuthorize("@analyticsAccess.team(#teamId)")
    public AnalyticsDtos.Dashboard dashboard(@RequestParam UUID teamId) { return service.dashboard(teamId); }
}
