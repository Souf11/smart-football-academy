package com.smartfootball.common.security;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

/** Authorization context derived exclusively from an already verified access token. */
public record Actor(String subject, Set<String> roles, Set<UUID> teamIds, Set<UUID> playerIds) {
    public Actor {
        if (subject == null || subject.isBlank()) {
            throw new AccessDeniedException("The access token must identify a subject");
        }
        roles = Set.copyOf(roles);
        teamIds = Set.copyOf(teamIds);
        playerIds = Set.copyOf(playerIds);
    }

    public static Actor from(Jwt jwt) {
        Object realmAccess = jwt.getClaims().get("realm_access");
        Object roles = realmAccess instanceof Map<?, ?> map ? map.get("roles") : null;
        return new Actor(jwt.getSubject(), strings(roles), ids(jwt.getClaims().get("team_ids")),
                ids(jwt.getClaims().get("player_ids")));
    }

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }

    public void requireRole(String... accepted) {
        if (isAdmin()) {
            return;
        }
        for (String role : accepted) {
            if (roles.contains(role)) {
                return;
            }
        }
        throw new AccessDeniedException("This role cannot perform the requested operation");
    }

    public void requireTeam(UUID teamId) {
        if (!isAdmin() && !teamIds.contains(teamId)) {
            throw new AccessDeniedException("Access to this team is not permitted");
        }
    }

    public void requirePlayer(UUID playerId, UUID teamId) {
        if (isAdmin() || ((roles.contains("COACH") || roles.contains("MEDICAL_STAFF")) && teamIds.contains(teamId))
                || ((roles.contains("PLAYER") || roles.contains("PARENT")) && playerIds.contains(playerId))) {
            return;
        }
        throw new AccessDeniedException("Access to this player is not permitted");
    }

    private static Set<String> strings(Object claim) {
        if (!(claim instanceof Collection<?> collection)) {
            return Set.of();
        }
        return collection.stream().filter(String.class::isInstance).map(String.class::cast)
                .collect(Collectors.toUnmodifiableSet());
    }

    private static Set<UUID> ids(Object claim) {
        return strings(claim).stream().flatMap(value -> {
            try {
                return java.util.stream.Stream.of(UUID.fromString(value));
            } catch (IllegalArgumentException ignored) {
                return java.util.stream.Stream.empty();
            }
        }).collect(Collectors.toUnmodifiableSet());
    }
}
