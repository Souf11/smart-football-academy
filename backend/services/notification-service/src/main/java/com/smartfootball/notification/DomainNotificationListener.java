package com.smartfootball.notification;

import com.smartfootball.common.messaging.DomainEvent;
import com.smartfootball.common.messaging.MessagingConfiguration;
import com.smartfootball.common.tenant.TenantContext;
import com.smartfootball.common.tenant.TenantOperations;
import java.util.*;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.*;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.stereotype.Component;

@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name="sfa.notifications.events.enabled",havingValue="true",matchIfMissing=true)
class NotificationRabbitConfiguration {
    static final String QUEUE="sfa.notification.domain";
    @Bean Declarables notificationBindings() {
        TopicExchange dead=new TopicExchange("sfa.notification.dead",true,false);
        Queue queue=QueueBuilder.durable(QUEUE).deadLetterExchange(dead.getName()).deadLetterRoutingKey("failed").build();
        Queue failed=QueueBuilder.durable("sfa.notification.failed").build();
        List<Declarable> bindings=new ArrayList<>(List.of(dead,queue,failed,BindingBuilder.bind(failed).to(dead).with("failed")));
        TopicExchange domain=new TopicExchange(MessagingConfiguration.DOMAIN_EXCHANGE,true,false);
        for(String type:List.of("attendance.recorded","session.completed","match.finished","match.convocations.published","payment.received","payment.overdue","report.published")) bindings.add(BindingBuilder.bind(queue).to(domain).with(type));
        return new Declarables(bindings);
    }
}

@Component
@ConditionalOnProperty(name="sfa.notifications.events.enabled",havingValue="true",matchIfMissing=true)
class DomainNotificationListener {
    private final NotificationService notifications;
    private final TenantOperations tenants;
    DomainNotificationListener(NotificationService notifications,TenantOperations tenants) { this.notifications=notifications; this.tenants=tenants; }
    @RabbitListener(queues=NotificationRabbitConfiguration.QUEUE)
    public void receive(DomainEvent event) {
        if(event==null || event.eventId()==null || event.academyId()==null || event.type()==null || event.payload()==null || event.version()!=1) throw new AmqpRejectAndDontRequeueException("Invalid domain event envelope");
        UUID teamId=uuid(event,"teamId"); UUID playerId=uuid(event,"playerId");
        String title; String body;
        switch(event.type()) {
            case "attendance.recorded" -> {
                String status=event.payload().path("status").asString("");
                if(!Set.of("ABSENT","LATE").contains(status)) return;
                if(playerId==null) throw new AmqpRejectAndDontRequeueException("Attendance reminder requires playerId");
                title="Suivi de presence"; body=status.equals("ABSENT") ? "Une absence a ete enregistree. Consultez le planning ou contactez le coach." : "Un retard a ete enregistre. Consultez le suivi des presences.";
            }
            case "session.completed" -> { title="Seance terminee"; body="Les presences de votre equipe sont disponibles."; }
            case "match.finished" -> { title="Resultat du match"; body="Le resultat du match de votre equipe est disponible."; }
            case "match.convocations.published" -> { title="Nouvelle convocation"; body="Une convocation a ete publiee. Confirmez votre disponibilite dans le planning."; }
            case "payment.received" -> { title="Paiement recu"; body="Votre paiement a ete enregistre. Le recu est disponible dans votre espace paiements."; }
            case "payment.overdue" -> { title="Rappel de cotisation"; body="Une cotisation est en retard. Consultez votre echeancier de paiement."; }
            case "report.published" -> { title="Rapport de performance disponible"; body="Le coach a valide un nouveau rapport. Consultez votre espace performances."; }
            default -> { return; }
        }
        if(teamId==null && playerId==null) throw new AmqpRejectAndDontRequeueException("Reminder requires teamId or playerId");
        String email=event.payload().path("recipientEmail").asString(null);
        if(email!=null) {
            try { new jakarta.mail.internet.InternetAddress(email,true).validate(); }
            catch(jakarta.mail.internet.AddressException e) { throw new AmqpRejectAndDontRequeueException("Invalid recipientEmail"); }
        }
        String recipientSubject=event.payload().path("recipientSubject").asString(null);
        tenants.register(event.academyId());
        TenantContext.runAs(event.academyId(),()->notifications.reminder(event.eventId(),teamId,playerId,title,body,recipientSubject,email));
    }
    private static UUID uuid(DomainEvent event,String key) {
        String value=event.payload().path(key).asString(null); if(value==null) return null;
        try { return UUID.fromString(value); } catch(IllegalArgumentException e) { throw new AmqpRejectAndDontRequeueException("Invalid "+key); }
    }
}
