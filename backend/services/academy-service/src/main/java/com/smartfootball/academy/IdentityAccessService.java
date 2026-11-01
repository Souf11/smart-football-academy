package com.smartfootball.academy;

import com.smartfootball.common.security.Actor;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class IdentityAccessService {
    private final IdentityAdminClient identities;
    private final AcademyService academies;
    private final AssignmentPlayerDirectory players;

    public IdentityAccessService(IdentityAdminClient identities, AcademyService academies,
            AssignmentPlayerDirectory players) {
        this.identities = identities;
        this.academies = academies;
        this.players = players;
    }

    public UserAssignments read(UUID subject, Jwt jwt) {
        Actor.from(jwt).requireRole("ADMIN");
        return identities.read(subject);
    }

    public UserAssignments replace(UUID subject, AccessAssignmentsRequest request, Jwt jwt) {
        Actor actor = Actor.from(jwt);
        actor.requireRole("ADMIN");
        Set<UUID> checkedTeams = new HashSet<>();
        for (UUID team : request.teamIds()) {
            requireActiveTeam(actor, team);
            checkedTeams.add(team);
        }
        for (UUID playerId : request.playerIds()) {
            var player = players.player(playerId, jwt);
            if (player.archived()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived players cannot receive new assignments");
            }
            if (checkedTeams.add(player.teamId())) {
                requireActiveTeam(actor, player.teamId());
            }
        }
        return identities.replace(subject, request);
    }

    private void requireActiveTeam(Actor actor, UUID teamId) {
        TeamResponse team;
        try {
            team = academies.team(actor, teamId);
        } catch (ResponseStatusException exception) {
            if (exception.getStatusCode().value() == 404) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assigned team does not exist");
            }
            throw exception;
        }
        if (team.archived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived teams cannot receive new assignments");
        }
    }
}
