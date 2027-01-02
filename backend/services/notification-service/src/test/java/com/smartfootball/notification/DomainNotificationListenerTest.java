package com.smartfootball.notification;

import tools.jackson.databind.ObjectMapper;
import com.smartfootball.common.messaging.DomainEvent;
import com.smartfootball.common.tenant.TenantOperations;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DomainNotificationListenerTest {
    private final ObjectMapper mapper=new ObjectMapper();
    @Test void familyRemindersAreScopedToPlayerAndDoNotIncludeAttendanceNotes() {
        var service=mock(NotificationService.class); var tenants=mock(TenantOperations.class);
        UUID eventId=UUID.randomUUID(),tenant=UUID.randomUUID(),player=UUID.randomUUID(),team=UUID.randomUUID();
        var event=new DomainEvent(eventId,1,"attendance.recorded",tenant,Instant.now(),mapper.valueToTree(Map.of("playerId",player,"teamId",team,"status","ABSENT","note","Private note")));
        new DomainNotificationListener(service,tenants).receive(event);
        verify(service).reminder(eq(eventId),eq(team),eq(player),anyString(),argThat(body->!body.contains("Private note")),isNull(),isNull());
    }
    @Test void neverSendsUnreviewedReportsOrOrdinaryPresentNotifications() {
        var service=mock(NotificationService.class); var tenants=mock(TenantOperations.class); var listener=new DomainNotificationListener(service,tenants);
        UUID tenant=UUID.randomUUID();
        listener.receive(new DomainEvent(UUID.randomUUID(),1,"report.generated",tenant,Instant.now(),mapper.valueToTree(Map.of("playerId",UUID.randomUUID()))));
        listener.receive(new DomainEvent(UUID.randomUUID(),1,"attendance.recorded",tenant,Instant.now(),mapper.valueToTree(Map.of("playerId",UUID.randomUUID(),"status","PRESENT"))));
        verifyNoInteractions(service);
    }
    @Test void rejectsInvalidEnvelopeAndMissingRecipientWithoutRequeueLoop() {
        var service=mock(NotificationService.class); var listener=new DomainNotificationListener(service,mock(TenantOperations.class));
        assertThatThrownBy(()->listener.receive(new DomainEvent(UUID.randomUUID(),2,"payment.overdue",UUID.randomUUID(),Instant.now(),mapper.createObjectNode())))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(()->listener.receive(new DomainEvent(UUID.randomUUID(),1,"payment.overdue",UUID.randomUUID(),Instant.now(),mapper.createObjectNode())))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(service);
    }
    @Test void rejectsMalformedEnvelopeFieldsAndIdentifiers() {
        var service=mock(NotificationService.class); var tenants=mock(TenantOperations.class); var listener=new DomainNotificationListener(service,tenants);
        UUID tenant=UUID.randomUUID(), team=UUID.randomUUID();
        var payload=mapper.valueToTree(Map.of("teamId",team.toString()));
        assertThatThrownBy(()->listener.receive(null)).isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(()->listener.receive(new DomainEvent(null,1,"payment.overdue",tenant,Instant.now(),payload)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(()->listener.receive(new DomainEvent(UUID.randomUUID(),1,"payment.overdue",null,Instant.now(),payload)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(()->listener.receive(new DomainEvent(UUID.randomUUID(),1,null,tenant,Instant.now(),payload)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(()->listener.receive(new DomainEvent(UUID.randomUUID(),1,"payment.overdue",tenant,Instant.now(),null)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(()->listener.receive(new DomainEvent(UUID.randomUUID(),1,"payment.overdue",tenant,Instant.now(),
                mapper.valueToTree(Map.of("teamId","not-a-uuid")))))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class).hasMessage("Invalid teamId");
        assertThatThrownBy(()->listener.receive(new DomainEvent(UUID.randomUUID(),1,"payment.overdue",tenant,Instant.now(),
                mapper.valueToTree(Map.of("teamId",team.toString(),"recipientEmail","not-an-email")))))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class).hasMessage("Invalid recipientEmail");
        verifyNoInteractions(service, tenants);
    }
    @Test void everySupportedDomainEventCreatesAScopedReminderWithValidatedRecipient() {
        var service=mock(NotificationService.class); var tenants=mock(TenantOperations.class); var listener=new DomainNotificationListener(service,tenants);
        Map<String,String> titles=Map.of(
                "attendance.recorded","Suivi de presence",
                "session.completed","Seance terminee",
                "match.finished","Resultat du match",
                "match.convocations.published","Nouvelle convocation",
                "payment.received","Paiement recu",
                "payment.overdue","Rappel de cotisation",
                "report.published","Rapport de performance disponible");
        UUID tenant=UUID.randomUUID(), team=UUID.randomUUID(), player=UUID.randomUUID();
        for(var entry : titles.entrySet()) {
            UUID eventId=UUID.randomUUID();
            var payload=mapper.valueToTree(Map.of("teamId",team.toString(),"playerId",player.toString(),"status","LATE",
                    "recipientEmail","parent@example.org","recipientSubject","parent-subject"));
            listener.receive(new DomainEvent(eventId,1,entry.getKey(),tenant,Instant.now(),payload));
            verify(service).reminder(eq(eventId),eq(team),eq(player),eq(entry.getValue()),anyString(),
                    eq("parent-subject"),eq("parent@example.org"));
        }
        verify(tenants,times(titles.size())).register(tenant);
    }
}
