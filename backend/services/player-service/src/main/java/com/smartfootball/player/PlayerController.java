package com.smartfootball.player;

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
@RequestMapping("/api/v1/players")
public class PlayerController {
    private final PlayerService service;

    PlayerController(PlayerService service) { this.service = service; }

    @GetMapping
    PageResponse<PlayerResponse> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) UUID teamId,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(Actor.from(jwt), teamId, includeArchived, page, size);
    }

    @GetMapping("/{id}")
    PlayerResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.get(Actor.from(jwt), id);
    }

    @PostMapping
    ResponseEntity<PlayerResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PlayerRequest request) {
        PlayerResponse response = service.create(Actor.from(jwt), request, jwt.getTokenValue());
        return ResponseEntity.created(URI.create("/api/v1/players/" + response.id())).body(response);
    }

    @PutMapping("/{id}")
    PlayerResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody PlayerRequest request) {
        return service.update(Actor.from(jwt), id, request, jwt.getTokenValue());
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.delete(Actor.from(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    PlayerResponse restore(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.restore(Actor.from(jwt), id, jwt.getTokenValue());
    }
}
