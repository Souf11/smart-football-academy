package com.smartfootball.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.*;

@RestController @RequestMapping("/api/v1/invitations")
public class InvitationController {
    private final InvitationService service;
    public InvitationController(InvitationService service) { this.service = service; }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    public Created create(@RequestBody @Valid Input input) { return service.create(input); }
    @GetMapping @PreAuthorize("hasRole('ADMIN')")
    public Page<View> list(@PageableDefault(size = 20, sort = "createdAt") Pageable page) { return service.list(page); }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasRole('ADMIN')")
    public void revoke(@PathVariable UUID id) { service.revoke(id); }
    @PostMapping("/{academyId}/{token}/accept") @PreAuthorize("isAuthenticated()")
    public View accept(@PathVariable UUID academyId, @PathVariable String token, @AuthenticationPrincipal Jwt account) {
        if (!token.matches("[A-Za-z0-9_-]{43}")) throw new IllegalArgumentException("Invalid invitation token.");
        return service.accept(academyId, token, account);
    }
    public record Input(@NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = "ADMIN|TECHNICAL_DIRECTOR|COACH|MEDICAL|ANALYST|PARENT|PLAYER") String role,
            @NotNull @Size(max = 100) List<@NotNull UUID> teamIds, @NotNull @Size(max = 100) List<@NotNull UUID> playerIds) {}
    public record View(UUID id, String email, String role, Instant expiresAt, Instant acceptedAt, boolean revoked, Long version) {}
    public record Created(View invitation, String acceptancePath) {}
}
