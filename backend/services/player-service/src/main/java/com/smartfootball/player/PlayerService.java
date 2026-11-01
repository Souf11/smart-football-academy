package com.smartfootball.player;

import com.smartfootball.common.security.Actor;
import com.smartfootball.common.web.PageBounds;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class PlayerService {
    private final PlayerRepository players;
    private final TeamClient teams;

    PlayerService(PlayerRepository players, TeamClient teams) {
        this.players = players;
        this.teams = teams;
    }

    public PageResponse<PlayerResponse> list(Actor actor, UUID teamId, int page, int size) {
        return list(actor, teamId, false, page, size);
    }

    public PageResponse<PlayerResponse> list(Actor actor, UUID teamId, boolean includeArchived, int page, int size) {
        actor.requireRole("ADMIN", "COACH", "MEDICAL_STAFF");
        if (teamId == null && !actor.isAdmin()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "teamId is required");
        }
        if (teamId != null) {
            actor.requireTeam(teamId);
        }
        PageBounds.validate(page, size);
        PageRequest paging = PageRequest.of(page, size, Sort.by("lastName", "firstName", "id"));
        Page<Player> result = includeArchived
                ? (teamId == null ? players.findAll(paging) : players.findByTeamId(teamId, paging))
                : (teamId == null ? players.findByArchivedFalse(paging) : players.findByTeamIdAndArchivedFalse(teamId, paging));
        return PageResponse.of(result.map(Player::response));
    }

    public PlayerResponse get(Actor actor, UUID id) {
        Player player = find(id);
        actor.requirePlayer(player.id, player.teamId);
        return player.response();
    }

    @Transactional
    public PlayerResponse create(Actor actor, PlayerRequest request, String bearerToken) {
        actor.requireRole("ADMIN", "COACH");
        actor.requireTeam(request.teamId());
        teams.requireActiveTeam(request.teamId(), bearerToken);
        return players.save(new Player(request)).response();
    }

    @Transactional
    public PlayerResponse update(Actor actor, UUID id, PlayerRequest request, String bearerToken) {
        actor.requireRole("ADMIN", "COACH");
        Player player = find(id);
        actor.requireTeam(player.teamId);
        actor.requireTeam(request.teamId());
        if (player.archived) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Restore this player before updating the profile");
        }
        if (!player.teamId.equals(request.teamId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A player's team cannot be changed");
        }
        teams.requireExistingTeam(player.teamId, bearerToken);
        player.update(request);
        return player.response();
    }

    @Transactional
    public void delete(Actor actor, UUID id) {
        actor.requireRole("ADMIN", "COACH");
        Player player = find(id);
        actor.requireTeam(player.teamId);
        player.archived = true;
    }

    @Transactional
    public PlayerResponse restore(Actor actor, UUID id, String bearerToken) {
        actor.requireRole("ADMIN", "COACH");
        Player player = find(id);
        actor.requireTeam(player.teamId);
        teams.requireActiveTeam(player.teamId, bearerToken);
        player.archived = false;
        return player.response();
    }

    private Player find(UUID id) {
        return players.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Player not found"));
    }
}
