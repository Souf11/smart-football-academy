package com.smartfootball.academy;

import com.smartfootball.common.security.Actor;
import com.smartfootball.common.web.PageBounds;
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
        return listAcademies(actor, false, page, size);
    }

    public PageResponse<AcademyResponse> listAcademies(Actor actor, boolean includeArchived, int page, int size) {
        actor.requireRole("ADMIN", "COACH", "ANALYST", "MEDICAL_STAFF");
        PageRequest paging = paging(page, size);
        Page<Academy> result = actor.isAdmin()
                ? (includeArchived ? academies.findAll(paging) : academies.findByArchivedFalse(paging))
                : academies.findAssigned(actor.teamIds(), includeArchived, paging);
        return PageResponse.of(result.map(Academy::response));
    }

    public AcademyResponse academy(Actor actor, UUID id) {
        actor.requireRole("ADMIN", "COACH", "ANALYST", "MEDICAL_STAFF");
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
        if (academy.archived) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Restore this academy before updating it");
        }
        academy.update(request);
        return academy.response();
    }

    @Transactional
    public void deleteAcademy(Actor actor, UUID id) {
        actor.requireRole("ADMIN");
        Academy academy = findAcademy(id);
        if (teams.existsByAcademyIdAndArchivedFalse(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Archive the academy's active teams first");
        }
        academy.archived = true;
    }

    @Transactional
    public AcademyResponse restoreAcademy(Actor actor, UUID id) {
        actor.requireRole("ADMIN");
        Academy academy = findAcademy(id);
        academy.archived = false;
        return academy.response();
    }

    public PageResponse<TeamResponse> listTeams(Actor actor, UUID academyId, int page, int size) {
        return listTeams(actor, academyId, false, page, size);
    }

    public PageResponse<TeamResponse> listTeams(Actor actor, UUID academyId, boolean includeArchived, int page, int size) {
        actor.requireRole("ADMIN", "COACH", "ANALYST", "MEDICAL_STAFF");
        PageRequest paging = paging(page, size);
        Page<Team> result;
        if (includeArchived && actor.isAdmin()) {
            result = academyId == null ? teams.findAll(paging) : teams.findByAcademyId(academyId, paging);
        } else if (includeArchived) {
            result = academyId == null ? teams.findByIdIn(actor.teamIds(), paging)
                    : teams.findByAcademyIdAndIdIn(academyId, actor.teamIds(), paging);
        } else if (actor.isAdmin()) {
            result = academyId == null ? teams.findByArchivedFalse(paging)
                    : teams.findByAcademyIdAndArchivedFalse(academyId, paging);
        } else {
            result = academyId == null ? teams.findByIdInAndArchivedFalse(actor.teamIds(), paging)
                    : teams.findByAcademyIdAndIdInAndArchivedFalse(academyId, actor.teamIds(), paging);
        }
        return PageResponse.of(result.map(Team::response));
    }

    public TeamResponse team(Actor actor, UUID id) {
        actor.requireRole("ADMIN", "COACH", "ANALYST", "MEDICAL_STAFF");
        actor.requireTeam(id);
        return findTeam(id).response();
    }

    @Transactional
    public TeamResponse createTeam(Actor actor, TeamRequest request) {
        actor.requireRole("ADMIN");
        requireActiveAcademy(request.academyId());
        return teams.save(new Team(request)).response();
    }

    @Transactional
    public TeamResponse updateTeam(Actor actor, UUID id, TeamRequest request) {
        actor.requireRole("ADMIN");
        Team team = findTeam(id);
        if (team.archived) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Restore this team before updating it");
        }
        if (!team.academyId.equals(request.academyId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A team's academy cannot be changed");
        }
        team.update(request);
        return team.response();
    }

    @Transactional
    public void deleteTeam(Actor actor, UUID id) {
        actor.requireRole("ADMIN");
        findTeam(id).archived = true;
    }

    @Transactional
    public TeamResponse restoreTeam(Actor actor, UUID id) {
        actor.requireRole("ADMIN");
        Team team = findTeam(id);
        requireActiveAcademy(team.academyId);
        team.archived = false;
        return team.response();
    }

    private Academy findAcademy(UUID id) {
        return academies.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Academy not found"));
    }

    private void requireActiveAcademy(UUID id) {
        if (findAcademy(id).archived) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Restore the academy before adding or restoring teams");
        }
    }

    private Team findTeam(UUID id) {
        return teams.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Team not found"));
    }

    private PageRequest paging(int page, int size) {
        PageBounds.validate(page, size);
        return PageRequest.of(page, size, Sort.by("name").ascending().and(Sort.by("id")));
    }
}
