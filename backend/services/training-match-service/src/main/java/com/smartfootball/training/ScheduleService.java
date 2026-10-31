package com.smartfootball.training;

import com.smartfootball.common.security.Actor;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class ScheduleService {
    private final ScheduleRepository repository;
    private final TeamDirectory teams;

    public ScheduleService(ScheduleRepository repository, TeamDirectory teams) {
        this.repository = repository;
        this.teams = teams;
    }

    public PageResponse<ScheduleResponse> list(ActivityType type, UUID teamId, int page, int size, Jwt jwt) {
        Actor actor = manager(jwt);
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be non-negative and size between 1 and 100");
        }
        if (!actor.isAdmin() && teamId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "teamId is required");
        }
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("startsAt"), Sort.Order.asc("id")));
        if (teamId != null) {
            actor.requireTeam(teamId);
            return PageResponse.from(repository.findAllByTypeAndTeamId(type, teamId, pageable)
                    .map(ScheduleResponse::from));
        }
        return PageResponse.from(repository.findAllByType(type, pageable).map(ScheduleResponse::from));
    }

    public ScheduleResponse get(ActivityType type, UUID id, Jwt jwt) {
        Actor actor = manager(jwt);
        var activity = find(type, id);
        actor.requireTeam(activity.teamId());
        return ScheduleResponse.from(activity);
    }

    @Transactional
    public ScheduleResponse create(ActivityType type, ScheduleRequest request, Jwt jwt) {
        Actor actor = manager(jwt);
        actor.requireTeam(request.teamId());
        validate(type, request);
        teams.requireExists(request.teamId(), jwt);
        return ScheduleResponse.from(repository.save(new ScheduledActivity(type, request)));
    }

    @Transactional
    public ScheduleResponse update(ActivityType type, UUID id, ScheduleRequest request, Jwt jwt) {
        Actor actor = manager(jwt);
        var activity = find(type, id);
        actor.requireTeam(activity.teamId());
        if (!activity.teamId().equals(request.teamId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "teamId cannot be changed");
        }
        validate(type, request);
        activity.update(request);
        return ScheduleResponse.from(repository.save(activity));
    }

    @Transactional
    public void delete(ActivityType type, UUID id, Jwt jwt) {
        Actor actor = manager(jwt);
        var activity = find(type, id);
        actor.requireTeam(activity.teamId());
        repository.delete(activity);
    }

    private Actor manager(Jwt jwt) {
        Actor actor = Actor.from(jwt);
        actor.requireRole("ADMIN", "COACH");
        return actor;
    }

    private ScheduledActivity find(ActivityType type, UUID id) {
        return repository.findByIdAndType(id, type)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Scheduled activity not found"));
    }

    private void validate(ActivityType type, ScheduleRequest request) {
        if (type == ActivityType.MATCH && (request.opponent() == null || request.opponent().isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "opponent is required for a match");
        }
        if (type == ActivityType.TRAINING && request.opponent() != null && !request.opponent().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "opponent is only available for matches");
        }
    }
}
