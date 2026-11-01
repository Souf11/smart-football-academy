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
@RequestMapping("/api/v1/academies")
public class AcademyController {
    private final AcademyService service;

    AcademyController(AcademyService service) { this.service = service; }

    @GetMapping
    PageResponse<AcademyResponse> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listAcademies(Actor.from(jwt), includeArchived, page, size);
    }

    @GetMapping("/{id}")
    AcademyResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.academy(Actor.from(jwt), id);
    }

    @PostMapping
    ResponseEntity<AcademyResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AcademyRequest request) {
        AcademyResponse response = service.createAcademy(Actor.from(jwt), request);
        return ResponseEntity.created(URI.create("/api/v1/academies/" + response.id())).body(response);
    }

    @PutMapping("/{id}")
    AcademyResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody AcademyRequest request) {
        return service.updateAcademy(Actor.from(jwt), id, request);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.deleteAcademy(Actor.from(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    AcademyResponse restore(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.restoreAcademy(Actor.from(jwt), id);
    }
}
