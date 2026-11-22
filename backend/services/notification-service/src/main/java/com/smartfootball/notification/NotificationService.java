package com.smartfootball.notification;

import com.smartfootball.common.api.*;
import com.smartfootball.common.security.AccessControl;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.smartfootball.notification.NotificationDtos.*;

@Service
@Transactional(readOnly=true)
class NotificationService {
    private final AnnouncementRepository announcements;
    private final NotificationContactRepository contacts;
    private final NotificationDeliveryRepository deliveries;
    private final AccessControl access;
    private final DeliveryProviders providers;
    NotificationService(AnnouncementRepository announcements,NotificationContactRepository contacts,NotificationDeliveryRepository deliveries,AccessControl access,DeliveryProviders providers) {
        this.announcements=announcements; this.contacts=contacts; this.deliveries=deliveries; this.access=access;
        this.providers=providers;
    }
    @Transactional ContactView register(PreferencesRequest preferences) {
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        Jwt jwt=(Jwt)authentication.getPrincipal();
        NotificationContact c=contacts.findBySubject(access.subject()).orElseGet(NotificationContact::new); c.subject=access.subject();
        c.email=Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")) ? jwt.getClaimAsString("email") : null;
        c.phone=Boolean.TRUE.equals(jwt.getClaimAsBoolean("phone_number_verified")) ? jwt.getClaimAsString("phone_number") : null;
        c.staff=authentication.getAuthorities().stream().anyMatch(a->Set.of("ROLE_ADMIN","ROLE_TECHNICAL_DIRECTOR","ROLE_COACH","ROLE_MEDICAL").contains(a.getAuthority()));
        c.parent=authentication.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_PARENT"));
        c.teamIds=uuidClaims(jwt,"team_ids"); c.playerIds=uuidClaims(jwt,"player_ids");
        String own=jwt.getClaimAsString("player_id"); if(own!=null) c.playerIds.add(UUID.fromString(own));
        c.inAppEnabled=preferences.inApp(); c.emailEnabled=preferences.email(); c.pushEnabled=preferences.push(); c.smsEnabled=preferences.sms(); c.whatsappEnabled=preferences.whatsapp();
        if (!preferences.push()) c.pushToken = null;
        else if (preferences.pushToken() != null && !preferences.pushToken().isBlank()) c.pushToken = preferences.pushToken();
        contacts.saveAndFlush(c);
        for(NotificationDelivery pending:deliveries.findByRecipientSubjectAndStatusIn(c.subject,Set.of(DeliveryStatus.PENDING,DeliveryStatus.RETRY))) {
            if(!c.enabled(pending.channel)) { pending.status=DeliveryStatus.SKIPPED; pending.failureReason="Disabled by recipient preferences"; }
        }
        return ContactView.of(c);
    }
    ContactView contact() { return ContactView.of(contacts.findBySubject(access.subject()).orElseThrow(()->new NotFoundException("Register notification preferences first"))); }
    @Transactional AnnouncementView announce(AnnouncementRequest request) {
        Announcement previous=announcements.findByOperationId(request.operationId()).orElse(null);
        if(previous!=null) {
            if(!previous.authorSubject.equals(access.subject()) || !Objects.equals(previous.teamId,request.teamId()) || !previous.title.equals(request.title().trim()) || !previous.body.equals(request.body().trim()) || !previous.requestedChannels.equals(channels(request.channels()))) throw new ConflictException("Operation ID already used for a different announcement");
            return view(previous);
        }
        Announcement a=new Announcement(); a.operationId=request.operationId(); a.teamId=request.teamId(); a.authorSubject=access.subject();
        a.title=request.title().trim(); a.body=request.body().trim(); a.requestedChannels=channels(request.channels()); a.kind=AnnouncementKind.TEAM_ANNOUNCEMENT; announcements.saveAndFlush(a);
        createDeliveries(a,contacts.team(request.teamId()),request.channels()); return view(a);
    }
    @Transactional AnnouncementView message(MessageRequest request) {
        Announcement previous=announcements.findByOperationId(request.operationId()).orElse(null);
        if(previous!=null) {
            if(!previous.authorSubject.equals(access.subject()) || !Objects.equals(previous.directRecipient,request.recipientSubject()) || !previous.title.equals(request.title().trim()) || !previous.body.equals(request.body().trim())) throw new ConflictException("Operation ID already used for a different message");
            return view(previous);
        }
        NotificationContact sender=contacts.findBySubject(access.subject()).orElseThrow(()->new ConflictException("Register notification contact first"));
        NotificationContact recipient=contacts.findBySubject(request.recipientSubject()).orElseThrow(()->new NotFoundException("Recipient is not registered"));
        if(!(access.isStaff() && recipient.parent || access.hasRole("PARENT") && recipient.staff)) throw new AccessDeniedException("Direct messaging is limited to staff and parents");
        if(Collections.disjoint(sender.teamIds,recipient.teamIds) && !access.isAdmin()) throw new AccessDeniedException("Sender and recipient must share a team");
        Announcement a=new Announcement(); a.operationId=request.operationId(); a.authorSubject=access.subject(); a.directRecipient=recipient.subject;
        a.title=request.title().trim(); a.body=request.body().trim(); a.requestedChannels="EMAIL,IN_APP"; a.kind=AnnouncementKind.DIRECT_MESSAGE; announcements.saveAndFlush(a);
        createDeliveries(a,List.of(recipient),Set.of(NotificationChannel.IN_APP,NotificationChannel.EMAIL)); return view(a);
    }
    Page<InboxView> inbox(int page,int size) { return deliveries.findByRecipientSubjectAndChannelAndStatusOrderByCreatedAtDesc(access.subject(),NotificationChannel.IN_APP,DeliveryStatus.DELIVERED,page(page,size)).map(InboxView::of); }
    long unread() { return deliveries.countByRecipientSubjectAndChannelAndStatusAndReadAtIsNull(access.subject(),NotificationChannel.IN_APP,DeliveryStatus.DELIVERED); }
    @Transactional InboxView read(UUID id) {
        NotificationDelivery d=deliveries.findByIdAndRecipientSubject(id,access.subject()).filter(x->x.channel==NotificationChannel.IN_APP && x.status==DeliveryStatus.DELIVERED).orElseThrow(()->new NotFoundException("Notification not found"));
        if(d.readAt==null) d.readAt=Instant.now(); return InboxView.of(deliveries.saveAndFlush(d));
    }
    Page<AnnouncementView> announcements(UUID teamId,int page,int size) { return announcements.findByTeamIdAndKindOrderByCreatedAtDesc(teamId,AnnouncementKind.TEAM_ANNOUNCEMENT,page(page,size)).map(a->new AnnouncementView(a.getId(),a.operationId,a.teamId,a.authorSubject,a.title,a.body,a.kind,a.getCreatedAt(),List.of())); }
    AnnouncementView announcement(UUID id) {
        Announcement a=announcements.findById(id).orElseThrow(()->new NotFoundException("Announcement not found"));
        if(a.authorSubject.equals(access.subject()) || access.isAdmin()) return view(a);
        if(Objects.equals(a.directRecipient,access.subject()) || (a.kind==AnnouncementKind.TEAM_ANNOUNCEMENT && a.teamId!=null && access.canAccessTeam(a.teamId))) return new AnnouncementView(a.getId(),a.operationId,a.teamId,a.authorSubject,a.title,a.body,a.kind,a.getCreatedAt(),List.of());
        throw new AccessDeniedException("Announcement access denied");
    }
    @Transactional AnnouncementView retry(UUID id) {
        Announcement a=announcements.findById(id).orElseThrow(()->new NotFoundException("Announcement not found"));
        if(!a.authorSubject.equals(access.subject()) && !access.isAdmin()) throw new AccessDeniedException("Only the author or administrator can retry deliveries");
        for(NotificationDelivery d:deliveries.findByAnnouncementId(id)) {
            if((d.status==DeliveryStatus.FAILED || d.status==DeliveryStatus.UNSUPPORTED) && d.destination!=null && providers.supported(d.channel)) {
                NotificationContact contact=contacts.findBySubject(d.recipientSubject).orElse(null);
                if(contact!=null && !contact.enabled(d.channel)) { d.status=DeliveryStatus.SKIPPED; d.failureReason="Disabled by recipient preferences"; }
                else { d.status=DeliveryStatus.PENDING; d.attempts=0; d.nextAttemptAt=Instant.now(); d.failureReason=null; }
            }
        }
        deliveries.flush(); return view(a);
    }
    @Transactional void reminder(UUID operationId,UUID teamId,UUID playerId,String title,String body,String recipientSubject,String recipientEmail) {
        if(announcements.findByOperationId(operationId).isPresent()) return;
        Announcement a=new Announcement(); a.operationId=operationId; a.teamId=teamId; a.authorSubject="system"; a.title=title; a.body=body; a.requestedChannels="EMAIL,IN_APP,PUSH"; a.kind=AnnouncementKind.DOMAIN_REMINDER;
        announcements.saveAndFlush(a);
        List<NotificationContact> recipients=new ArrayList<>(playerId!=null ? contacts.family(playerId) : contacts.team(teamId));
        if(recipientEmail!=null && recipients.stream().noneMatch(c->recipientEmail.equalsIgnoreCase(c.email))) {
            NotificationContact emailOnly=new NotificationContact(); emailOnly.subject=recipientSubject!=null ? recipientSubject : "payment-email-"+UUID.nameUUIDFromBytes(recipientEmail.toLowerCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            emailOnly.email=recipientEmail; emailOnly.inAppEnabled=recipientSubject!=null; emailOnly.pushEnabled=false; recipients.add(emailOnly);
        }
        createDeliveries(a,recipients,Set.of(NotificationChannel.IN_APP,NotificationChannel.EMAIL,NotificationChannel.PUSH));
    }
    private void createDeliveries(Announcement a,List<NotificationContact> recipients,Set<NotificationChannel> channels) {
        for(NotificationContact recipient:recipients) for(NotificationChannel channel:channels) {
            NotificationDelivery d=new NotificationDelivery(); d.announcement=a; d.recipientSubject=recipient.subject; d.channel=channel;
            d.destination=switch(channel) { case EMAIL -> recipient.email; case PUSH -> recipient.pushToken; default -> recipient.phone; };
            if(!recipient.enabled(channel)) { d.status=DeliveryStatus.SKIPPED; d.failureReason="Disabled by recipient preferences"; }
            else if(channel==NotificationChannel.IN_APP) { d.status=DeliveryStatus.DELIVERED; d.deliveredAt=Instant.now(); }
            else if(d.destination!=null && providers.supported(channel)) d.status=DeliveryStatus.PENDING;
            else { d.status=DeliveryStatus.UNSUPPORTED; d.failureReason=channel==NotificationChannel.EMAIL ? "No verified recipient email" : "Delivery provider is not configured"; }
            deliveries.save(d);
        }
        deliveries.flush();
    }
    private AnnouncementView view(Announcement a) { return new AnnouncementView(a.getId(),a.operationId,a.teamId,a.authorSubject,a.title,a.body,a.kind,a.getCreatedAt(),deliveries.findByAnnouncementId(a.getId()).stream().map(DeliveryView::of).toList()); }
    private static Set<UUID> uuidClaims(Jwt jwt,String name) {
        List<String> values=jwt.getClaimAsStringList(name); if(values==null) return new HashSet<>();
        return new HashSet<>(values.stream().map(UUID::fromString).toList());
    }
    private static String channels(Set<NotificationChannel> channels) { return channels.stream().map(Enum::name).sorted().collect(java.util.stream.Collectors.joining(",")); }
    List<ContactSummary> directory(UUID teamId) { return contacts.team(teamId).stream().filter(c->access.isStaff() ? c.parent : c.staff).map(c->new ContactSummary(c.subject,c.staff,c.parent)).toList(); }
    private static Pageable page(int page,int size) { if(page<0 || size<1 || size>100) throw new IllegalArgumentException("page must be nonnegative and size between 1 and 100"); return PageRequest.of(page,size); }
}
