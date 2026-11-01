package com.smartfootball.payment;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "payments")
class Payment {
    @Id UUID id;
    @Column(nullable = false) UUID playerId;
    @Column(nullable = false) UUID teamId;
    @Column(nullable = false, precision = 10, scale = 2) BigDecimal amount;
    @Column(nullable = false, length = 3) String currency;
    @Column(nullable = false) LocalDate dueDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16) PaymentStatus status;

    protected Payment() { }

    Payment(CreatePayment request) {
        id = UUID.randomUUID();
        playerId = request.playerId();
        teamId = request.teamId();
        amount = request.amount().setScale(2);
        currency = "MAD";
        dueDate = request.dueDate();
        status = PaymentStatus.PENDING;
    }
}
