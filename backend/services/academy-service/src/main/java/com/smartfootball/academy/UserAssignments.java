package com.smartfootball.academy;

import java.util.Set;
import java.util.UUID;

/** Intentionally excludes names, email, credentials, roles and other identity attributes. */
public record UserAssignments(String subject, Set<UUID> teamIds, Set<UUID> playerIds) {
    public UserAssignments {
        teamIds = Set.copyOf(teamIds);
        playerIds = Set.copyOf(playerIds);
    }
}
