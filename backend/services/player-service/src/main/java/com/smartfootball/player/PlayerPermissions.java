package com.smartfootball.player;

import com.smartfootball.common.security.AccessControl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Component("playerAccess") @Transactional(readOnly = true)
public class PlayerPermissions {
    private final PlayerRepository players;
    private final GuardianRepository guardians;
    private final AccessControl access;
    private final PlayerTeamMembershipRepository memberships;
    public PlayerPermissions(PlayerRepository players, GuardianRepository guardians, AccessControl access,
                             PlayerTeamMembershipRepository memberships) {
        this.players = players; this.guardians = guardians; this.access = access; this.memberships = memberships;
    }
    boolean role(String role) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }
    public boolean isFamily(UUID id) {
        if (!(role("PARENT") || role("PLAYER"))) return false;
        return access.isFamilyOf(id) || players.findById(id).map(p -> role("PLAYER") && access.subject().equals(p.getSubject())).orElse(false)
                || (role("PARENT") && guardians.existsByPlayerIdAndSubject(id, access.subject()));
    }
    public boolean canRead(UUID id) {
        return role("ADMIN") || role("TECHNICAL_DIRECTOR") || role("MEDICAL") || isFamily(id)
                || (role("COACH") && assignedCoach(id));
    }
    public boolean canEvaluate(UUID id) {
        return role("TECHNICAL_DIRECTOR")
                || (role("COACH") && assignedCoach(id));
    }
    private boolean assignedCoach(UUID id) {
        return players.findById(id).map(p -> (p.getTeamId() != null && access.canAccessTeam(p.getTeamId()))
                || memberships.findByPlayerIdOrderByTeamId(id).stream().anyMatch(m -> access.canAccessTeam(m.getTeamId()))).orElse(false);
    }
    public boolean canReadDocuments(UUID id) { return role("ADMIN") || isFamily(id); }
}
