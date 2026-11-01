package com.smartfootball.medical;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/medical-records")
class MedicalController {
    private final MedicalService service;

    MedicalController(MedicalService service) { this.service = service; }

    @GetMapping
    PageResponse<MedicalRecordResponse> list(@RequestParam UUID playerId, @RequestParam UUID teamId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal Jwt jwt) {
        return service.list(playerId, teamId, page, size, jwt);
    }

    @GetMapping("/{id}")
    MedicalRecordResponse get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return service.get(id, jwt);
    }

    @PostMapping
    ResponseEntity<MedicalRecordResponse> create(@Valid @RequestBody CreateMedicalRecord request,
            @AuthenticationPrincipal Jwt jwt) {
        var response = service.create(request, jwt);
        return ResponseEntity.created(URI.create("/api/v1/medical-records/" + response.id())).body(response);
    }
}
