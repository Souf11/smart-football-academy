package com.smartfootball.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfootball.common.tenant.TenantContext;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;

@RestController @RequestMapping("/api/v1") @Validated
class CardPaymentController {
    private final CardPaymentService cards;
    private final YouCanPayClient provider;
    private final ObjectMapper mapper;
    CardPaymentController(CardPaymentService cards, YouCanPayClient provider, ObjectMapper mapper) {
        this.cards = cards; this.provider = provider; this.mapper = mapper;
    }
    @PostMapping("/payments/{id}/checkout") @PreAuthorize("hasAnyRole('ADMIN','PLAYER','PARENT')")
    CardPaymentService.CheckoutView checkout(@PathVariable UUID id,
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String key) { return cards.checkout(id, key); }
    @PostMapping("/payment-webhooks/youcanpay/{academyId}")
    Map<String, String> webhook(@PathVariable UUID academyId, @RequestHeader(value = "X-YOUCANPAY-SIGNATURE", required = false) String signature,
                                @RequestBody byte[] body) throws IOException {
        provider.verifySignature(body, signature);
        var event = mapper.readTree(body);
        if (event == null) throw new IllegalArgumentException("Webhook body is required");
        TenantContext.runAs(academyId, () -> cards.webhook(event));
        return Map.of("status", "ok");
    }
}
