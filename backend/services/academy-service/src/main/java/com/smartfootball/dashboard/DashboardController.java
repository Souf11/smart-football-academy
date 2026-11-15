package com.smartfootball.dashboard;

import com.smartfootball.common.security.AccessControl;
import com.smartfootball.common.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@RestController
public class DashboardController {
    private final JdbcTemplate jdbc;
    private final DashboardRemoteClient remote;
    private final AccessControl access;
    public DashboardController(JdbcTemplate jdbc, DashboardRemoteClient remote, AccessControl access) { this.jdbc = jdbc; this.remote = remote; this.access = access; }
    @GetMapping("/api/v1/dashboard")
    @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL','ANALYST','PLAYER','PARENT')")
    public Map<String, Object> dashboard(@RequestParam(required = false) UUID teamId,
            @RequestParam(required = false) UUID playerId, @AuthenticationPrincipal Jwt jwt) {
        boolean management = access.hasAnyRole("ADMIN", "TECHNICAL_DIRECTOR");
        boolean family = access.hasAnyRole("PLAYER", "PARENT") && !access.isStaff();
        if (family && !access.isFamilyOf(playerId)) throw new AccessDeniedException("Select one of your linked players.");
        if (teamId != null && !access.canAccessTeam(teamId)) throw new AccessDeniedException("This team is outside your assignment.");
        if (!management && !family && teamId == null && !access.hasRole("MEDICAL")) throw new IllegalArgumentException("Select one of your assigned teams.");
        var result = new LinkedHashMap<String, Object>();
        UUID academy = TenantContext.requireAcademyId();
        if (management) {
            result.put("players", count("select count(*) from players where academy_id = ?", academy));
            result.put("teams", count("select count(*) from teams where academy_id = ?", academy));
            result.put("coaches", count("select count(*) from coaches where academy_id = ?", academy));
            result.put("recordedDomainChangesLast30Days", jdbc.queryForObject("select count(*) from domain_outbox where academy_id = ? and created_at >= ?", Long.class, academy, Timestamp.from(Instant.now().minus(30, ChronoUnit.DAYS))));
        }
        if (teamId != null) {
            // Membership subquery includes both primary and additional teams.
            result.put("teamPlayers", jdbc.queryForObject("select count(*) from players p where p.academy_id = ? and (p.team_id = ? or exists (select 1 from player_team_memberships m where m.academy_id = ? and m.player_id = p.id and m.team_id = ?))", Long.class, academy, teamId, academy, teamId));
            result.put("attendance", remote.read("attendance", "/api/v1/trainings/summary?teamId=" + teamId, jwt.getTokenValue()));
            result.put("performance", remote.read("performance", "/api/v1/analytics/dashboard?teamId=" + teamId, jwt.getTokenValue()));
        }
        if (access.isAdmin() || family) result.put("finance", remote.read("finance", "/api/v1/payments/summary" + (playerId == null ? "" : "?playerId=" + playerId), jwt.getTokenValue()));
        if (family) result.put("performance", remote.read("performance", "/api/v1/analytics/players/" + playerId + "/progression", jwt.getTokenValue()));
        if (playerId != null && (access.hasRole("MEDICAL") || access.isFamilyOf(playerId)))
            result.put("medical", remote.read("medical", "/api/v1/medical/players/" + playerId + "/load-summary?through=" + java.time.LocalDate.now(java.time.ZoneId.of("Africa/Casablanca")), jwt.getTokenValue()));
        return result;
    }
    private long count(String query, UUID academy) { return Objects.requireNonNull(jdbc.queryForObject(query, Long.class, academy)); }
}
