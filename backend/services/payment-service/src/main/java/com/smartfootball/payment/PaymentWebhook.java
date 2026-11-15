package com.smartfootball.payment;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.util.UUID;

@Getter @Setter @Entity @Table(name = "payment_webhook_inbox")
class PaymentWebhook extends TenantEntity {
    @Column(nullable = false, length = 255) private String providerEventId;
    @Column(nullable = false) private UUID providerTransactionId;
}
