package com.smartfootball.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.UUID;

@Component("access")
public class AccessControl {
    public boolean isAdmin() { return hasRole("ADMIN"); }
    public boolean isStaff() { return hasAnyRole("ADMIN", "TECHNICAL_DIRECTOR", "COACH", "MEDICAL", "ANALYST"); }
    public boolean hasRole(String role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }
    public boolean hasAnyRole(String... roles) { for (String role : roles) if (hasRole(role)) return true; return false; }
    public boolean canAccessTeam(UUID teamId) {
        return teamId != null && (hasAnyRole("ADMIN", "TECHNICAL_DIRECTOR") || assignedTeamIds().contains(teamId));
    }
    public List<UUID> assignedTeamIds() {
        return scopeIds("team_ids");
    }
    public boolean canAccessPlayer(UUID playerId) {
        return playerId != null && (hasAnyRole("ADMIN", "TECHNICAL_DIRECTOR", "MEDICAL") || isFamilyOf(playerId));
    }
    public boolean isFamilyOf(UUID playerId) {
        return playerId != null && hasAnyRole("PLAYER", "PARENT") && scopeIds("player_ids", "player_id").contains(playerId);
    }
    public String subject() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt) || jwt.getSubject() == null)
            throw new org.springframework.security.access.AccessDeniedException("A verified account is required.");
        return jwt.getSubject();
    }
    private List<UUID> scopeIds(String... claimNames) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) return List.of();
        return AuthenticationClaims.scopeIds(jwt, claimNames);
    }
}
