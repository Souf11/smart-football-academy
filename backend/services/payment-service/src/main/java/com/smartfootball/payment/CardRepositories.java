package com.smartfootball.payment;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

interface CardAttemptRepository extends JpaRepository<CardAttempt, UUID> {
    Optional<CardAttempt> findByCheckoutKey(String key);
    Optional<CardAttempt> findFirstByPaymentIdAndStatusOrderByCreatedAtDesc(UUID paymentId, String status);
    Optional<CardAttempt> findByProviderTransactionId(UUID providerTransactionId);
}
interface PaymentWebhookRepository extends JpaRepository<PaymentWebhook, UUID> { boolean existsByProviderEventId(String providerEventId); }
