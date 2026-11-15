package com.smartfootball.payment;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "card_attempts")
class CardAttempt extends TenantEntity {
    @Column(nullable = false) private UUID paymentId;
    @Column(nullable = false) private UUID providerTransactionId;
    @Column(nullable = false, length = 255) private String token;
    @Column(nullable = false, length = 100) private String checkoutKey;
    @Column(nullable = false, length = 20) private String status = "PENDING";
}
