package com.smartfootball.academy;

import com.smartfootball.common.security.Actor;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/access")
public class IdentityAccessController {
    private final IdentityAccessService service;

    public IdentityAccessController(IdentityAccessService service) {
        this.service = service;
    }

    @GetMapping("/me")
    UserAssignments me(@AuthenticationPrincipal Jwt jwt) {
        Actor actor = Actor.from(jwt);
        return new UserAssignments(actor.subject(), actor.teamIds(), actor.playerIds());
    }

    @GetMapping("/users/{subject}/assignments")
    UserAssignments read(@PathVariable UUID subject, @AuthenticationPrincipal Jwt jwt) {
        return service.read(subject, jwt);
    }

    @PutMapping("/users/{subject}/assignments")
    UserAssignments replace(@PathVariable UUID subject, @Valid @RequestBody AccessAssignmentsRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return service.replace(subject, request, jwt);
    }
}
