package com.smartfootball.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;
import static com.smartfootball.payment.PaymentDtos.*;

@RestController @RequestMapping("/api/v1") @Validated
@PreAuthorize("hasAnyRole('ADMIN','PLAYER','PARENT')")
class PaymentController {
    private final PaymentService payments;
    private final ReceiptService receipts;
    PaymentController(PaymentService payments, ReceiptService receipts) { this.payments = payments; this.receipts = receipts; }
    @GetMapping("/payments") Page<PaymentView> list(@RequestParam(required = false) UUID playerId,
            @PageableDefault(size = 20, sort = {"dueDate", "id"}) Pageable page) { return payments.list(playerId, page); }
    @GetMapping("/payments/{id}") PaymentView get(@PathVariable UUID id) { return payments.get(id); }
    @GetMapping("/payments/summary") PaymentSummary summary(@RequestParam(required = false) UUID playerId) { return payments.summary(playerId); }
    @PostMapping("/payments") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    PaymentView create(@Valid @RequestBody InvoiceInput input) { return payments.create(input); }
    @PostMapping("/payment-plans") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasRole('ADMIN')")
    List<PaymentView> plan(@Valid @RequestBody PlanInput input) { return payments.plan(input); }
    @PutMapping("/payments/{id}") @PreAuthorize("hasRole('ADMIN')")
    PaymentView update(@PathVariable UUID id, @Valid @RequestBody InvoiceUpdate input) { return payments.update(id, input); }
    @PostMapping("/payments/{id}/settle") @PreAuthorize("hasRole('ADMIN')")
    PaymentView settle(@PathVariable UUID id, @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String key,
                       @Valid @RequestBody SettlementInput input) { return payments.settle(id, key, input); }
    @DeleteMapping("/payments/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasRole('ADMIN')")
    void cancel(@PathVariable UUID id) { payments.cancel(id); }
    @GetMapping(value = "/payments/{id}/receipt", produces = MediaType.APPLICATION_PDF_VALUE)
    ResponseEntity<byte[]> receipt(@PathVariable UUID id) {
        byte[] bytes = receipts.render(payments.receiptPayment(id));
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=receipt-" + id + ".pdf")
                .contentType(MediaType.APPLICATION_PDF).contentLength(bytes.length).body(bytes);
    }
}
