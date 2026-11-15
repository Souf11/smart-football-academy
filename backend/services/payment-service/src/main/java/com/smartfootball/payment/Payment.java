package com.smartfootball.payment;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "payments")
class Payment extends TenantEntity {
    @Column(nullable = false) private UUID playerId;
    @Column(nullable = false, length = 120) private String clientReference;
    @Column(nullable = false, length = 200) private String planLabel;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal amount;
    @Column(nullable = false, length = 3) private String currency = "MAD";
    @Column(nullable = false) private LocalDate dueDate;
    @Column(nullable = false, length = 20) private String status = "PENDING";
    @Column(length = 20) private String mode;
    @Column(length = 120) private String settlementReference;
    @Column(length = 100) private String idempotencyKey;
    private Instant paidAt;
    @Column(length = 255) private String receivedBy;
    @Column(length = 254) private String recipientEmail;
    @Column(length = 255) private String recipientSubject;
    private LocalDate lastReminderOn;
    @Column(nullable = false) private boolean onlinePending;
}
