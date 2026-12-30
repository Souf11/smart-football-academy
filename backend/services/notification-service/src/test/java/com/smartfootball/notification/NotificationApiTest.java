package com.smartfootball.notification;

import tools.jackson.databind.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:notification;MODE=PostgreSQL;DB_CLOSE_DELAY=-1","spring.datasource.username=sa","spring.datasource.password=","spring.jpa.hibernate.ddl-auto=validate","sfa.security.require-staff-mfa=false","sfa.messaging.dispatch-enabled=false","sfa.notifications.delivery.enabled=false","sfa.notifications.events.enabled=false","spring.rabbitmq.listener.simple.auto-startup=false","management.health.mail.enabled=false"})
@AutoConfigureMockMvc
class NotificationApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean JavaMailSender mail;
    @Autowired NotificationService service;
    @Autowired NotificationContactRepository contacts;
    @Autowired DeliveryProcessor deliveryProcessor;
    private final UUID tenant=UUID.randomUUID();
    private final UUID team=UUID.randomUUID();
    private RequestPostProcessor account(String subject,String role,UUID academy,UUID teamId) {
        return jwt().jwt(j->j.subject(subject).claim("academy_id",academy.toString()).claim("team_ids",List.of(teamId.toString())).claim("email",subject+"@example.test").claim("email_verified",true))
                .authorities(new SimpleGrantedAuthority("ROLE_"+role));
    }
    private RequestPostProcessor coach() { return account("coach","COACH",tenant,team); }
    private RequestPostProcessor parent() { return account("parent","PARENT",tenant,team); }
    private void register(RequestPostProcessor user) throws Exception {
        mvc.perform(put("/api/v1/notifications/preferences").with(user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"inApp\":true,\"email\":true,\"push\":true,\"sms\":true,\"whatsapp\":false}")).andExpect(status().isOk());
    }
    private JsonNode announce(UUID operation,Set<String> channels) throws Exception {
        return json.readTree(mvc.perform(post("/api/v1/announcements").with(coach()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("operationId",operation,"teamId",team,"title","Training","body","Bring boots","channels",channels))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }
    @Test void persistsInboxAndTruthfulProviderStatusAndDeduplicatesRequests() throws Exception {
        register(parent()); UUID operation=UUID.randomUUID(); JsonNode announcement=announce(operation,Set.of("IN_APP","EMAIL","SMS"));
        org.assertj.core.api.Assertions.assertThat(announcement.get("deliveries").size()).isEqualTo(3);
        org.assertj.core.api.Assertions.assertThat(announcement.get("deliveries").findValuesAsString("status")).containsExactlyInAnyOrder("DELIVERED","PENDING","UNSUPPORTED");
        org.assertj.core.api.Assertions.assertThat(announce(operation,Set.of("IN_APP","EMAIL","SMS")).get("id")).isEqualTo(announcement.get("id"));
        mvc.perform(get("/api/v1/notifications/unread").with(parent())).andExpect(status().isOk()).andExpect(jsonPath("$.unread").value(1));
        JsonNode inbox=json.readTree(mvc.perform(get("/api/v1/notifications").with(parent())).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)).andReturn().getResponse().getContentAsString());
        String notification=inbox.get("content").get(0).get("id").asString("");
        mvc.perform(put("/api/v1/notifications/"+notification+"/read").with(coach())).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/notifications/"+notification+"/read").with(parent())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/notifications/unread").with(parent())).andExpect(jsonPath("$.unread").value(0));
        mvc.perform(post("/api/v1/announcements").with(coach()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("operationId",operation,"teamId",team,"title","Training","body","Bring boots","channels",Set.of("IN_APP")))))
                .andExpect(status().isConflict());
    }
    @Test void restrictsAnnouncementsToStaffAndTheirTeams() throws Exception {
        String request=json.writeValueAsString(Map.of("operationId",UUID.randomUUID(),"teamId",team,"title","Title","body","Body","channels",Set.of("IN_APP")));
        mvc.perform(post("/api/v1/announcements").with(parent()).contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/announcements").with(account("other","COACH",tenant,UUID.randomUUID())).contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isForbidden());
    }
    @Test void allowsStaffParentMessagingWithinSharedTeamOnly() throws Exception {
        register(coach()); register(parent());
        String request=json.writeValueAsString(Map.of("operationId",UUID.randomUUID(),"recipientSubject","coach","title","Question","body","When is training?"));
        mvc.perform(post("/api/v1/notifications/messages").with(parent()).contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/notifications").with(coach())).andExpect(jsonPath("$.totalElements").value(1));
        var stranger=account("stranger","PARENT",tenant,UUID.randomUUID()); register(stranger);
        mvc.perform(post("/api/v1/notifications/messages").with(stranger).contentType(MediaType.APPLICATION_JSON).content(request.replace("Question","Other question"))).andExpect(status().isConflict());
        String other=json.writeValueAsString(Map.of("operationId",UUID.randomUUID(),"recipientSubject","coach","title","Question","body","When is training?"));
        mvc.perform(post("/api/v1/notifications/messages").with(stranger).contentType(MediaType.APPLICATION_JSON).content(other)).andExpect(status().isForbidden());
    }
    @Test void doesNotLeakInboxOrAnnouncementsAcrossAcademies() throws Exception {
        register(parent()); JsonNode a=announce(UUID.randomUUID(),Set.of("IN_APP"));
        var other=account("parent","ADMIN",UUID.randomUUID(),team);
        mvc.perform(get("/api/v1/notifications").with(other)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/announcements/"+a.get("id").asString("")).with(other)).andExpect(status().isNotFound());
    }
    @Test void honorsDisabledInAppPreferences() throws Exception {
        mvc.perform(put("/api/v1/notifications/preferences").with(parent()).contentType(MediaType.APPLICATION_JSON).content("{\"inApp\":false,\"email\":false,\"push\":false,\"sms\":false,\"whatsapp\":false}")).andExpect(status().isOk());
        announce(UUID.randomUUID(),Set.of("IN_APP"));
        mvc.perform(get("/api/v1/notifications/unread").with(parent())).andExpect(jsonPath("$.unread").value(0));
        mvc.perform(get("/api/v1/notifications").with(parent())).andExpect(jsonPath("$.totalElements").value(0));
    }
    @Test void registersPreferencesWithMalformedLegacyScopeClaims() throws Exception {
        UUID player = UUID.fromString("d2ba2ae3-ce44-47d5-95e1-2861eb9dec7b");
        var parent = jwt().jwt(j -> j.subject("legacy-parent").claim("academy_id", tenant.toString())
                        .claim("team_ids", List.of(team.toString().toUpperCase(Locale.ROOT), "legacy-team"))
                        .claim("player_ids", List.of(player.toString().toUpperCase(Locale.ROOT), "1-1-1-1-1"))
                        .claim("player_id", "legacy-player"))
                .authorities(new SimpleGrantedAuthority("ROLE_PARENT"));
        register(parent);
        mvc.perform(get("/api/v1/notifications/preferences").with(parent)).andExpect(status().isOk())
                .andExpect(jsonPath("$.teamIds.length()").value(1)).andExpect(jsonPath("$.teamIds[0]").value(team.toString()))
                .andExpect(jsonPath("$.playerIds.length()").value(1)).andExpect(jsonPath("$.playerIds[0]").value(player.toString()));
    }
    @Test void preservesDeviceRegistrationWhenAnotherClientUpdatesPreferences() throws Exception {
        mvc.perform(put("/api/v1/notifications/preferences").with(parent()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"inApp\":true,\"push\":true,\"pushToken\":\"device-token\"}")).andExpect(status().isOk());
        register(parent());
        com.smartfootball.common.tenant.TenantContext.runAs(tenant, () ->
                org.assertj.core.api.Assertions.assertThat(contacts.findBySubject("parent").orElseThrow().pushToken).isEqualTo("device-token"));

        mvc.perform(put("/api/v1/notifications/preferences").with(parent()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"inApp\":true,\"push\":false}")).andExpect(status().isOk());
        com.smartfootball.common.tenant.TenantContext.runAs(tenant, () ->
                org.assertj.core.api.Assertions.assertThat(contacts.findBySubject("parent").orElseThrow().pushToken).isNull());
    }
    @Test void processesEmailAndDomainRemindersDurablyAndIdempotently() throws Exception {
        register(parent()); UUID operation=UUID.randomUUID();
        com.smartfootball.common.tenant.TenantContext.runAs(tenant,()->service.reminder(operation,team,null,"Reminder","Review the planning",null,null));
        com.smartfootball.common.tenant.TenantContext.runAs(tenant,()->service.reminder(operation,team,null,"Reminder","Review the planning",null,null));
        mvc.perform(get("/api/v1/notifications").with(parent())).andExpect(jsonPath("$.totalElements").value(1));
        com.smartfootball.common.tenant.TenantContext.runAs(tenant,()->deliveryProcessor.process());
        org.mockito.Mockito.verify(mail).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
    }
    @Test void disablingEmailSuppressesAlreadyQueuedDeliveries() throws Exception {
        register(parent()); JsonNode a=announce(UUID.randomUUID(),Set.of("EMAIL"));
        mvc.perform(put("/api/v1/notifications/preferences").with(parent()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"inApp\":true,\"email\":false,\"push\":false,\"sms\":false,\"whatsapp\":false}")).andExpect(status().isOk());
        com.smartfootball.common.tenant.TenantContext.runAs(tenant,()->deliveryProcessor.process());
        org.mockito.Mockito.verify(mail,org.mockito.Mockito.never()).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
        mvc.perform(get("/api/v1/announcements/"+a.get("id").asString("")).with(coach())).andExpect(status().isOk()).andExpect(jsonPath("$.deliveries[0].status").value("SKIPPED"));
    }
    @Test void anonymousRequestsAreRejected() throws Exception { mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized()); }
}
