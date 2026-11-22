package com.smartfootball.academy;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;
import static com.smartfootball.academy.AcademyDtos.*;

@RestController @RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR')")
class AcademyController {
    private final AcademyService service;
    AcademyController(AcademyService service) { this.service = service; }

    @GetMapping("/branches") Page<BranchView> branches(@PageableDefault(size = 20, sort = "name") Pageable page) { return service.branches(page); }
    @GetMapping("/branches/{id}") BranchView branch(@PathVariable UUID id) { return service.branch(id); }
    @PostMapping("/branches") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    BranchView createBranch(@Valid @RequestBody BranchInput input) { return service.saveBranch(null, input); }
    @PutMapping("/branches/{id}") @PreAuthorize("hasRole('ADMIN')")
    BranchView updateBranch(@PathVariable UUID id, @Valid @RequestBody BranchInput input) { return service.saveBranch(id, input); }
    @DeleteMapping("/branches/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasRole('ADMIN')")
    void deleteBranch(@PathVariable UUID id) { service.deleteBranch(id); }

    @GetMapping("/facilities") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH')")
    Page<FacilityView> facilities(@RequestParam(required = false) UUID branchId,
            @PageableDefault(size = 20, sort = "name") Pageable page) { return service.facilities(branchId, page); }
    @GetMapping("/facilities/{id}") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH')")
    FacilityView facility(@PathVariable UUID id) { return service.facility(id); }
    @PostMapping("/facilities") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    FacilityView createFacility(@Valid @RequestBody FacilityInput input) { return service.saveFacility(null, input); }
    @PutMapping("/facilities/{id}") @PreAuthorize("hasRole('ADMIN')")
    FacilityView updateFacility(@PathVariable UUID id, @Valid @RequestBody FacilityInput input) { return service.saveFacility(id, input); }
    @DeleteMapping("/facilities/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasRole('ADMIN')")
    void deleteFacility(@PathVariable UUID id) { service.deleteFacility(id); }

    @GetMapping("/coaches") Page<CoachView> coaches(@RequestParam(required = false) UUID branchId,
            @PageableDefault(size = 20, sort = "lastName") Pageable page) { return service.coaches(branchId, page); }
    @GetMapping("/coaches/{id}") CoachView coach(@PathVariable UUID id) { return service.coach(id); }
    @PostMapping("/coaches") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    CoachView createCoach(@Valid @RequestBody CoachInput input) { return service.saveCoach(null, input); }
    @PutMapping("/coaches/{id}") @PreAuthorize("hasRole('ADMIN')")
    CoachView updateCoach(@PathVariable UUID id, @Valid @RequestBody CoachInput input) { return service.saveCoach(id, input); }
    @DeleteMapping("/coaches/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasRole('ADMIN')")
    void deleteCoach(@PathVariable UUID id) { service.deleteCoach(id); }

    @GetMapping("/teams") @PreAuthorize("isAuthenticated()")
    Page<TeamView> teams(@RequestParam(required = false) UUID branchId,
            @PageableDefault(size = 20, sort = "name") Pageable page) { return service.teams(branchId, page); }
    @GetMapping("/teams/{id}") @PreAuthorize("@access.canAccessTeam(#id)")
    TeamView team(@PathVariable UUID id) { return service.team(id); }
    @PostMapping("/teams") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    TeamView createTeam(@Valid @RequestBody TeamInput input) { return service.saveTeam(null, input); }
    @PutMapping("/teams/{id}") @PreAuthorize("hasRole('ADMIN')")
    TeamView updateTeam(@PathVariable UUID id, @Valid @RequestBody TeamInput input) { return service.saveTeam(id, input); }
    @DeleteMapping("/teams/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasRole('ADMIN')")
    void deleteTeam(@PathVariable UUID id) { service.deleteTeam(id); }
}
