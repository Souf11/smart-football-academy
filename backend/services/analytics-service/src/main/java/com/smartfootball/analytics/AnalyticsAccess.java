package com.smartfootball.analytics;

import com.smartfootball.common.security.AccessControl;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component("analyticsAccess")
public class AnalyticsAccess {
    private final AccessControl access;
    private final PlayerReportRepository reports;
    private final ReportConsentClient consent;
    private final AnalysisRunRepository runs;
    public AnalyticsAccess(AccessControl access, PlayerReportRepository reports, ReportConsentClient consent,
                           AnalysisRunRepository runs) {
        this.access = access; this.reports = reports; this.consent = consent; this.runs = runs;
    }
    public boolean team(UUID id) { return access.isStaff() && access.canAccessTeam(id); }
    public boolean player(UUID id) {
        return access.canAccessPlayer(id) && (!access.isFamilyOf(id) || consent.allowed(id));
    }
    public boolean job(UUID jobId) {
        return runs.findByJobId(jobId).map(run -> team(run.getTeamId())).orElse(access.isAdmin());
    }
    public boolean report(UUID id) {
        return reports.findDetailedById(id).map(r -> team(r.run.getTeamId())
                || (r.reviewedAt != null && player(r.playerId))).orElse(access.isAdmin());
    }
    public boolean review(UUID id) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean coach = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_COACH") || a.getAuthority().equals("ROLE_TECHNICAL_DIRECTOR"));
        return coach && reports.findDetailedById(id).map(r -> access.canAccessTeam(r.run.getTeamId())).orElse(false);
    }
}
