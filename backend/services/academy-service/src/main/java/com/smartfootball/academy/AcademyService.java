package com.smartfootball.academy;

import com.smartfootball.common.security.Actor;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class AcademyService {
    private final AcademyRepository academies;
    private final TeamRepository teams;

    AcademyService(AcademyRepository academies, TeamRepository teams) {
        this.academies = academies;
        this.teams = teams;
    }

    public PageResponse<AcademyResponse> listAcademies(Actor actor, int page, int size) {
        actor.requireRole("ADMIN");
        return PageResponse.of(academies.findAll(paging(page, size)).map(Academy::response));
    }

    public AcademyResponse academy(Actor actor, UUID id) {
        actor.requireRole("ADMIN", "COACH");
        if (!actor.isAdmin() && !teams.existsByAcademyIdAndIdIn(id, actor.teamIds())) {
            throw new AccessDeniedException("Academy is outside your assigned teams");
        }
        return findAcademy(id).response();
    }

    @Transactional
    public AcademyResponse createAcademy(Actor actor, AcademyRequest request) {
        actor.requireRole("ADMIN");
        return academies.save(new Academy(request)).response();
    }

    @Transactional
    public AcademyResponse updateAcademy(Actor actor, UUID id, AcademyRequest request) {
        actor.requireRole("ADMIN");
        Academy academy = findAcademy(id);
        academy.update(request);
        return academy.response();
    }

    @Transactional
    public void deleteAcademy(Actor actor, UUID id) {
        actor.requireRole("ADMIN");
        Academy academy = findAcademy(id);
        if (teams.existsByAcademyId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Delete the academy's teams first");
        }
        academies.delete(academy);
    }

    public PageResponse<TeamResponse> listTeams(Actor actor, UUID academyId, int page, int size) {
        actor.requireRole("ADMIN", "COACH");
        PageRequest paging = paging(page, size);
        Page<Team> result;
        if (actor.isAdmin()) {
            result = academyId == null ? teams.findAll(paging) : teams.findByAcademyId(academyId, paging);
        } else {
            result = academyId == null ? teams.findByIdIn(actor.teamIds(), paging)
                    : teams.findByAcademyIdAndIdIn(academyId, actor.teamIds(), paging);
        }
        return PageResponse.of(result.map(Team::response));
    }

    public TeamResponse team(Actor actor, UUID id) {
        actor.requireRole("ADMIN", "COACH");
        actor.requireTeam(id);
        return findTeam(id).response();
    }

    @Transactional
    public TeamResponse createTeam(Actor actor, TeamRequest request) {
        actor.requireRole("ADMIN");
        findAcademy(request.academyId());
        return teams.save(new Team(request)).response();
    }

    @Transactional
    public TeamResponse updateTeam(Actor actor, UUID id, TeamRequest request) {
        actor.requireRole("ADMIN");
        Team team = findTeam(id);
        if (!team.academyId.equals(request.academyId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A team's academy cannot be changed");
        }
        team.update(request);
        return team.response();
    }

    @Transactional
    public void deleteTeam(Actor actor, UUID id) {
        actor.requireRole("ADMIN");
        teams.delete(findTeam(id));
    }

    private Academy findAcademy(UUID id) {
        return academies.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Academy not found"));
    }

    private Team findTeam(UUID id) {
        return teams.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));
    }

    private PageRequest paging(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be nonnegative and size between 1 and 100");
        }
        return PageRequest.of(page, size, Sort.by("name").ascending().and(Sort.by("id")));
    }
}
