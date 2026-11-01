package com.smartfootball.payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record PaymentResponse(UUID id, UUID playerId, UUID teamId, BigDecimal amount, String currency,
        LocalDate dueDate, PaymentStatus status) {
    static PaymentResponse from(Payment payment) {
        return new PaymentResponse(payment.id, payment.playerId, payment.teamId, payment.amount,
                payment.currency, payment.dueDate, payment.status);
    }
}
