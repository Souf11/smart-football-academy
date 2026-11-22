package com.smartfootball.player;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;
import static com.smartfootball.player.PlayerDtos.*;

@RestController @RequestMapping("/api/v1") @Validated
class PlayerController {
    private final PlayerService service;
    PlayerController(PlayerService service) { this.service = service; }

    @GetMapping("/players") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL')")
    Page<PlayerView> list(@RequestParam(required = false) UUID teamId, @RequestParam(required = false) @Size(max = 20) String category,
                         @RequestParam(required = false) @Size(max = 100) String query,
                         @PageableDefault(size = 20, sort = "lastName") Pageable page) { return service.list(teamId, category, query, page); }
    @GetMapping("/players/mine") @PreAuthorize("hasAnyRole('PARENT','PLAYER')")
    Page<PlayerView> mine(@org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.oauth2.jwt.Jwt jwt,
                         @PageableDefault(size = 20, sort = "lastName") Pageable page) {
        return service.familyPlayers(jwt, page);
    }
    @GetMapping("/players/{id}") @PreAuthorize("@playerAccess.canRead(#id)")
    PlayerView get(@PathVariable UUID id) { return service.get(id); }
    @PostMapping("/players") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    PlayerView create(@Valid @RequestBody PlayerInput input) { return service.save(null, input); }
    @PostMapping("/player-preregistrations") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('PARENT')")
    PlayerView preregister(@Valid @RequestBody PreregistrationInput input,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.oauth2.jwt.Jwt jwt) {
        return service.preregister(input, jwt);
    }
    @PostMapping("/players/{id}/approve") @PreAuthorize("hasRole('ADMIN')")
    PlayerView approve(@PathVariable UUID id) { return service.approve(id); }
    @PutMapping("/players/{id}") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR')")
    PlayerView update(@PathVariable UUID id, @Valid @RequestBody PlayerInput input) { return service.save(id, input); }
    @DeleteMapping("/players/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasRole('ADMIN')")
    void delete(@PathVariable UUID id) { service.delete(id); }
    @GetMapping("/players/{id}/teams") @PreAuthorize("@playerAccess.canRead(#id)")
    java.util.List<TeamMembershipView> teams(@PathVariable UUID id) { return service.teams(id); }
    @PutMapping("/players/{id}/teams/{teamId}") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR')")
    TeamMembershipView addTeam(@PathVariable UUID id, @PathVariable UUID teamId) { return service.addTeam(id, teamId); }
    @DeleteMapping("/players/{id}/teams/{teamId}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR')")
    void removeTeam(@PathVariable UUID id, @PathVariable UUID teamId) { service.removeTeam(id, teamId); }

    @GetMapping("/players/{id}/guardians") @PreAuthorize("hasRole('ADMIN') or @playerAccess.isFamily(#id)")
    Page<GuardianView> guardians(@PathVariable UUID id, @PageableDefault(size = 20) Pageable page) { return service.guardians(id, page); }
    @PostMapping("/players/{id}/guardians") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    GuardianView addGuardian(@PathVariable UUID id, @Valid @RequestBody GuardianInput input) { return service.addGuardian(id, input); }
    @DeleteMapping("/players/{id}/guardians/{guardianId}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasRole('ADMIN')")
    void deleteGuardian(@PathVariable UUID id, @PathVariable UUID guardianId) { service.deleteGuardian(id, guardianId); }

    @GetMapping("/players/{id}/consents") @PreAuthorize("hasRole('ADMIN') or @playerAccess.isFamily(#id)")
    Page<ConsentView> consents(@PathVariable UUID id, @PageableDefault(size = 20, sort = "recordedAt", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable page) { return service.consents(id, page); }
    @PostMapping("/players/{id}/consents") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("@playerAccess.isFamily(#id)")
    ConsentView consent(@PathVariable UUID id, @Valid @RequestBody ConsentInput input) { return service.consent(id, input); }
    @GetMapping("/players/teams/{teamId}/video-consent") @PreAuthorize("hasRole('ADMIN') or @access.canAccessTeam(#teamId)")
    PlayerService.TeamVideoConsent videoConsent(@PathVariable UUID teamId) { return service.videoConsent(teamId); }
    @GetMapping("/players/teams/{teamId}/roster-ids") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','MEDICAL') or (hasRole('COACH') and @access.canAccessTeam(#teamId))")
    java.util.List<UUID> rosterIds(@PathVariable UUID teamId) { return service.rosterIds(teamId); }

    @GetMapping("/players/{id}/documents") @PreAuthorize("@playerAccess.canReadDocuments(#id)")
    Page<DocumentView> documents(@PathVariable UUID id, @PageableDefault(size = 20) Pageable page) { return service.documents(id, page); }
    @GetMapping("/player-documents/expiring") @PreAuthorize("hasRole('ADMIN')")
    Page<DocumentView> expiring(@RequestParam LocalDate from, @RequestParam LocalDate to, @PageableDefault(size = 20, sort = "expiresOn") Pageable page) { return service.expiringDocuments(from, to, page); }

    @GetMapping("/players/{id}/measurements") @PreAuthorize("@playerAccess.canRead(#id)")
    Page<MeasurementView> measurements(@PathVariable UUID id, @PageableDefault(size = 20, sort = "measuredOn", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable page) { return service.measurements(id, page); }
    @PostMapping("/players/{id}/measurements") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('MEDICAL') or @playerAccess.canEvaluate(#id)")
    MeasurementView measurement(@PathVariable UUID id, @Valid @RequestBody MeasurementInput input) { return service.measurement(id, input); }

    @GetMapping("/evaluation-criteria") @PreAuthorize("hasAnyRole('ADMIN','TECHNICAL_DIRECTOR','COACH','MEDICAL')")
    Page<CriterionView> criteria(@PageableDefault(size = 20, sort = "name") Pageable page) { return service.criteria(page); }
    @PostMapping("/evaluation-criteria") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('TECHNICAL_DIRECTOR')")
    CriterionView criterion(@Valid @RequestBody CriterionInput input) { return service.criterion(null, input); }
    @PutMapping("/evaluation-criteria/{id}") @PreAuthorize("hasRole('TECHNICAL_DIRECTOR')")
    CriterionView updateCriterion(@PathVariable UUID id, @Valid @RequestBody CriterionInput input) { return service.criterion(id, input); }
    @GetMapping("/players/{id}/evaluations") @PreAuthorize("@playerAccess.canRead(#id)")
    Page<EvaluationView> evaluations(@PathVariable UUID id, @PageableDefault(size = 20, sort = "evaluatedOn", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable page) { return service.evaluations(id, page); }
    @PostMapping("/players/{id}/evaluations") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("@playerAccess.canEvaluate(#id)")
    EvaluationView evaluate(@PathVariable UUID id, @Valid @RequestBody EvaluationInput input) { return service.evaluation(id, null, input); }
    @PutMapping("/players/{id}/evaluations/{evaluationId}") @PreAuthorize("@playerAccess.canEvaluate(#id)")
    EvaluationView updateEvaluation(@PathVariable UUID id, @PathVariable UUID evaluationId, @Valid @RequestBody EvaluationInput input) { return service.evaluation(id, evaluationId, input); }
    @PostMapping("/players/{id}/evaluations/{evaluationId}/validate") @PreAuthorize("hasRole('TECHNICAL_DIRECTOR')")
    EvaluationView validateEvaluation(@PathVariable UUID id, @PathVariable UUID evaluationId) { return service.validateEvaluation(id, evaluationId); }
    @DeleteMapping("/players/{id}/evaluations/{evaluationId}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasRole('TECHNICAL_DIRECTOR')")
    void deleteEvaluation(@PathVariable UUID id, @PathVariable UUID evaluationId) { service.deleteEvaluation(id, evaluationId); }
}
