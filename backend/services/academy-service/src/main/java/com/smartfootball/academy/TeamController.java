package com.smartfootball.academy;

import com.smartfootball.common.security.Actor;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/teams")
public class TeamController {
    private final AcademyService service;

    TeamController(AcademyService service) { this.service = service; }

    @GetMapping
    PageResponse<TeamResponse> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) UUID academyId,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listTeams(Actor.from(jwt), academyId, includeArchived, page, size);
    }

    @GetMapping("/{id}")
    TeamResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.team(Actor.from(jwt), id);
    }

    @PostMapping
    ResponseEntity<TeamResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TeamRequest request) {
        TeamResponse response = service.createTeam(Actor.from(jwt), request);
        return ResponseEntity.created(URI.create("/api/v1/teams/" + response.id())).body(response);
    }

    @PutMapping("/{id}")
    TeamResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody TeamRequest request) {
        return service.updateTeam(Actor.from(jwt), id, request);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.deleteTeam(Actor.from(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    TeamResponse restore(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.restoreTeam(Actor.from(jwt), id);
    }
}
