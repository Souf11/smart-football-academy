package com.smartfootball.payment;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class PaymentDtos {
    private PaymentDtos() {}
    public record InvoiceInput(@NotNull UUID playerId, @NotBlank @Size(max = 120) String clientReference,
                               @NotBlank @Size(max = 200) String planLabel,
                               @NotNull @DecimalMin("0.01") @DecimalMax("9999999999.99") @Digits(integer = 10, fraction = 2) BigDecimal amount,
                               @NotNull LocalDate dueDate, @Email @Size(max = 254) String recipientEmail,
                               @Size(max = 255) String recipientSubject) {}
    public record PlanInput(@NotNull UUID playerId, @NotBlank @Size(max = 80) String clientReference,
                            @NotBlank @Size(max = 150) String planLabel,
                            @NotNull @DecimalMin("0.01") @DecimalMax("9999999999.99") @Digits(integer = 10, fraction = 2) BigDecimal installmentAmount,
                            @NotNull LocalDate firstDueDate, @NotBlank @Pattern(regexp = "MONTHLY|ANNUAL") String frequency,
                            @Min(1) @Max(24) int installments, @Email @Size(max = 254) String recipientEmail,
                            @Size(max = 255) String recipientSubject) {}
    public record SettlementInput(@NotBlank @Pattern(regexp = "CASH|BANK_TRANSFER") String mode,
                                  @NotBlank @Size(max = 120) String reference, @NotNull @PositiveOrZero Long version) {}
    public record InvoiceUpdate(@NotBlank @Size(max = 200) String planLabel,
                                @NotNull @DecimalMin("0.01") @DecimalMax("9999999999.99") @Digits(integer = 10, fraction = 2) BigDecimal amount,
                                @NotNull LocalDate dueDate, @Email @Size(max = 254) String recipientEmail,
                                @Size(max = 255) String recipientSubject, @NotNull @PositiveOrZero Long version) {}
    public record PaymentView(UUID id, UUID playerId, String clientReference, String planLabel, BigDecimal amount,
                              String currency, LocalDate dueDate, String status, String mode, String settlementReference,
                              Instant paidAt, String receiptNumber, long version) {
        static PaymentView of(Payment e) {
            String status = e.getStatus().equals("PENDING") && e.getDueDate().isBefore(LocalDate.now()) ? "OVERDUE" : e.getStatus();
            return new PaymentView(e.getId(), e.getPlayerId(), e.getClientReference(), e.getPlanLabel(), e.getAmount(), e.getCurrency(),
                    e.getDueDate(), status, e.getMode(), e.getSettlementReference(), e.getPaidAt(),
                    e.getStatus().equals("PAID") ? "SFA-" + e.getId().toString().toUpperCase(java.util.Locale.ROOT) : null, e.getVersion());
        }
    }
    public record PaymentSummary(String currency, BigDecimal collected, BigDecimal pending, BigDecimal overdue) {}
}
