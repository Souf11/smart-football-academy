package com.smartfootball.player;

import com.smartfootball.common.security.Actor;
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
        actor.requireRole("ADMIN", "COACH");
        if (teamId == null && !actor.isAdmin()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "teamId is required");
        }
        if (teamId != null) {
            actor.requireTeam(teamId);
        }
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be nonnegative and size between 1 and 100");
        }
        PageRequest paging = PageRequest.of(page, size, Sort.by("lastName", "firstName", "id"));
        Page<Player> result = teamId == null ? players.findAll(paging) : players.findByTeamId(teamId, paging);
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
        teams.requireTeam(request.teamId(), bearerToken);
        return players.save(new Player(request)).response();
    }

    @Transactional
    public PlayerResponse update(Actor actor, UUID id, PlayerRequest request, String bearerToken) {
        actor.requireRole("ADMIN", "COACH");
        Player player = find(id);
        actor.requireTeam(player.teamId);
        actor.requireTeam(request.teamId());
        if (!player.teamId.equals(request.teamId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A player's team cannot be changed");
        }
        teams.requireTeam(player.teamId, bearerToken);
        player.update(request);
        return player.response();
    }

    @Transactional
    public void delete(Actor actor, UUID id) {
        actor.requireRole("ADMIN", "COACH");
        Player player = find(id);
        actor.requireTeam(player.teamId);
        players.delete(player);
    }

    private Player find(UUID id) {
        return players.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Player not found"));
    }
}
