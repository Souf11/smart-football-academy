package com.smartfootball.payment;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Page<Payment> findByPlayerIdAndTeamId(UUID playerId, UUID teamId, Pageable pageable);
}
