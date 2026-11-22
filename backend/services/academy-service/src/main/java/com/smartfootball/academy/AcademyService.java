package com.smartfootball.academy;

import com.smartfootball.common.api.ConflictException;
import com.smartfootball.common.api.NotFoundException;
import com.smartfootball.common.security.AccessControl;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;
import java.util.UUID;
import com.smartfootball.common.messaging.EventPublisher;
import static com.smartfootball.academy.AcademyDtos.*;

@Service @Transactional(readOnly = true)
class AcademyService {
    private final BranchRepository branches;
    private final FacilityRepository facilities;
    private final CoachRepository coaches;
    private final TeamRepository teams;
    private final EventPublisher events;
    private final AccessControl access;
    AcademyService(BranchRepository branches, FacilityRepository facilities, CoachRepository coaches, TeamRepository teams,
                   EventPublisher events, AccessControl access) {
        this.branches = branches; this.facilities = facilities; this.coaches = coaches; this.teams = teams;
        this.events = events; this.access = access;
    }
    Page<BranchView> branches(Pageable page) { return branches.findAll(page).map(BranchView::of); }
    BranchView branch(UUID id) { return BranchView.of(requireBranch(id)); }
    private Branch requireBranch(UUID id) { return branches.findById(id).orElseThrow(() -> new NotFoundException("Branch not found")); }
    private Coach requireCoach(UUID id) { return coaches.findById(id).orElseThrow(() -> new NotFoundException("Coach not found")); }
    private Team requireTeam(UUID id) { return teams.findById(id).orElseThrow(() -> new NotFoundException("Team not found")); }
    private Facility requireFacility(UUID id) { return facilities.findById(id).orElseThrow(() -> new NotFoundException("Facility not found")); }
    private void version(AcademyEntity entity, Long expected) {
        if (expected == null || !java.util.Objects.equals(expected, entity.getVersion())) throw new ConflictException("Supply the current version when updating this resource");
    }
    @Transactional BranchView saveBranch(UUID id, BranchInput input) {
        Branch e = id == null ? new Branch() : requireBranch(id);
        if (id != null) version(e, input.version());
        e.setName(input.name().trim()); e.setCity(input.city().trim()); e.setAddress(input.address().trim());
        return BranchView.of(branches.saveAndFlush(e));
    }
    @Transactional void deleteBranch(UUID id) {
        Branch e = requireBranch(id);
        if (facilities.existsByBranchId(id) || coaches.existsByBranchId(id) || teams.existsByBranchId(id))
            throw new ConflictException("Remove the branch's facilities, coaches, and teams first");
        branches.delete(e);
    }
    Page<FacilityView> facilities(UUID branchId, Pageable page) {
        return (branchId == null ? facilities.findAll(page) : facilities.findByBranchId(branchId, page)).map(FacilityView::of);
    }
    FacilityView facility(UUID id) { return FacilityView.of(requireFacility(id)); }
    @Transactional FacilityView saveFacility(UUID id, FacilityInput input) {
        requireBranch(input.branchId());
        Facility e = id == null ? new Facility() : requireFacility(id);
        if (id != null) version(e, input.version());
        e.setBranchId(input.branchId()); e.setName(input.name().trim()); e.setType(input.type());
        e.setCapacity(input.capacity()); e.setAvailable(input.available());
        return FacilityView.of(facilities.saveAndFlush(e));
    }
    @Transactional void deleteFacility(UUID id) { facilities.delete(requireFacility(id)); }
    Page<CoachView> coaches(UUID branchId, Pageable page) {
        return (branchId == null ? coaches.findAll(page) : coaches.findByBranchId(branchId, page)).map(CoachView::of);
    }
    CoachView coach(UUID id) { return CoachView.of(requireCoach(id)); }
    @Transactional CoachView saveCoach(UUID id, CoachInput input) {
        requireBranch(input.branchId());
        Coach e = id == null ? new Coach() : requireCoach(id);
        if (id != null) {
            version(e, input.version());
            if (!input.branchId().equals(e.getBranchId()) && teams.existsByCoachId(id))
                throw new ConflictException("Reassign the coach's teams before changing branch");
        }
        e.setBranchId(input.branchId()); e.setSubject(input.subject().trim());
        e.setFirstName(input.firstName().trim()); e.setLastName(input.lastName().trim());
        e.setEmail(input.email().trim().toLowerCase(Locale.ROOT)); e.setQualification(input.qualification());
        return CoachView.of(coaches.saveAndFlush(e));
    }
    @Transactional void deleteCoach(UUID id) {
        Coach e = requireCoach(id);
        if (teams.existsByCoachId(id)) throw new ConflictException("Reassign the coach's teams first");
        coaches.delete(e);
    }
    Page<TeamView> teams(UUID branchId, Pageable page) {
        if (access.hasAnyRole("ADMIN", "TECHNICAL_DIRECTOR"))
            return (branchId == null ? teams.findAll(page) : teams.findByBranchId(branchId, page)).map(TeamView::of);
        var ids = access.assignedTeamIds();
        if (ids.isEmpty()) return Page.empty(page);
        return (branchId == null ? teams.findByIdIn(ids, page) : teams.findByBranchIdAndIdIn(branchId, ids, page)).map(TeamView::of);
    }
    TeamView team(UUID id) { return TeamView.of(requireTeam(id)); }
    @Transactional TeamView saveTeam(UUID id, TeamInput input) {
        requireBranch(input.branchId());
        if (input.coachId() != null && !requireCoach(input.coachId()).getBranchId().equals(input.branchId()))
            throw new ConflictException("Coach and team must belong to the same branch");
        String[] years = input.season().split("-");
        if (Integer.parseInt(years[1]) != Integer.parseInt(years[0]) + 1)
            throw new IllegalArgumentException("A season must contain consecutive years");
        Team e = id == null ? new Team() : requireTeam(id);
        if (id != null) version(e, input.version());
        e.setBranchId(input.branchId()); e.setCoachId(input.coachId()); e.setName(input.name().trim());
        e.setCategory(input.category()); e.setSeason(input.season());
        TeamView view = TeamView.of(teams.saveAndFlush(e));
        events.publish(id == null ? "team.created" : "team.updated", view);
        return view;
    }
    @Transactional void deleteTeam(UUID id) {
        teams.delete(requireTeam(id));
        events.publish("team.deleted", java.util.Map.of("teamId", id));
    }
}
