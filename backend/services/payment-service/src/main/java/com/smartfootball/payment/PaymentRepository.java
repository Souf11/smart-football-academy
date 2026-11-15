package com.smartfootball.payment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

interface PaymentRepository extends JpaRepository<Payment, UUID> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    java.util.Optional<Payment> findForUpdate(@Param("id") UUID id);
    Page<Payment> findByPlayerId(UUID playerId, Pageable page);
    @Query("select p from Payment p where p.status = 'PENDING' and p.dueDate < :today and (p.lastReminderOn is null or p.lastReminderOn < :today)")
    Page<Payment> overdueForReminder(@Param("today") LocalDate today, Pageable page);
    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.status = 'PAID' and (:playerId is null or p.playerId = :playerId)")
    BigDecimal collected(@Param("playerId") UUID playerId);
    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.status = 'PENDING' and p.dueDate >= :today and (:playerId is null or p.playerId = :playerId)")
    BigDecimal pending(@Param("playerId") UUID playerId, @Param("today") LocalDate today);
    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.status = 'PENDING' and p.dueDate < :today and (:playerId is null or p.playerId = :playerId)")
    BigDecimal overdue(@Param("playerId") UUID playerId, @Param("today") LocalDate today);
}
