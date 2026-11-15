package com.smartfootball.notification;

import java.time.Instant;
import java.util.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;

interface AnnouncementRepository extends JpaRepository<Announcement,UUID> {
    Optional<Announcement> findByOperationId(UUID operationId);
    Page<Announcement> findByTeamIdAndKindOrderByCreatedAtDesc(UUID teamId,AnnouncementKind kind,Pageable pageable);
}
interface NotificationContactRepository extends JpaRepository<NotificationContact,UUID> {
    Optional<NotificationContact> findBySubject(String subject);
    @Query("select distinct c from NotificationContact c join c.teamIds t where t = :teamId")
    List<NotificationContact> team(UUID teamId);
    @Query("select distinct c from NotificationContact c join c.playerIds p where p = :playerId")
    List<NotificationContact> family(UUID playerId);
}
interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery,UUID> {
    @EntityGraph(attributePaths="announcement")
    Page<NotificationDelivery> findByRecipientSubjectAndChannelAndStatusOrderByCreatedAtDesc(String recipientSubject,NotificationChannel channel,DeliveryStatus status,Pageable pageable);
    @EntityGraph(attributePaths="announcement")
    Optional<NotificationDelivery> findByIdAndRecipientSubject(UUID id,String recipientSubject);
    @EntityGraph(attributePaths="announcement")
    List<NotificationDelivery> findByAnnouncementId(UUID announcementId);
    List<NotificationDelivery> findByRecipientSubjectAndStatusIn(String recipientSubject,Set<DeliveryStatus> statuses);
    long countByRecipientSubjectAndChannelAndStatusAndReadAtIsNull(String recipientSubject,NotificationChannel channel,DeliveryStatus status);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths="announcement")
    @Query("select d from NotificationDelivery d where d.status in :statuses and d.nextAttemptAt <= :now order by d.nextAttemptAt")
    List<NotificationDelivery> pending(Set<DeliveryStatus> statuses,Instant now,Pageable pageable);
}
