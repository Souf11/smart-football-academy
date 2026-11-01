package com.smartfootball.payment;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments")
class PaymentController {
    private final PaymentService service;

    PaymentController(PaymentService service) { this.service = service; }

    @GetMapping
    PageResponse<PaymentResponse> list(@RequestParam UUID playerId, @RequestParam UUID teamId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal Jwt jwt) {
        return service.list(playerId, teamId, page, size, jwt);
    }

    @GetMapping("/{id}")
    PaymentResponse get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) { return service.get(id, jwt); }

    @PostMapping
    ResponseEntity<PaymentResponse> create(@Valid @RequestBody CreatePayment request, @AuthenticationPrincipal Jwt jwt) {
        var response = service.create(request, jwt);
        return ResponseEntity.created(URI.create("/api/v1/payments/" + response.id())).body(response);
    }

    @PatchMapping("/{id}/status")
    PaymentResponse status(@PathVariable UUID id, @Valid @RequestBody UpdatePaymentStatus request,
            @AuthenticationPrincipal Jwt jwt) {
        return service.updateStatus(id, request, jwt);
    }
}
