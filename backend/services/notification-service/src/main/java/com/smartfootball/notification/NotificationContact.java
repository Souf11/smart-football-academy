package com.smartfootball.notification;

import com.smartfootball.common.persistence.TenantEntity;
import jakarta.persistence.*;
import java.util.*;

@Entity
@Table(name="notification_contacts",uniqueConstraints=@UniqueConstraint(columnNames={"academy_id","subject"}))
class NotificationContact extends TenantEntity {
    @Column(nullable=false,length=255) String subject;
    @Column(length=320) String email;
    @Column(length=30) String phone;
    @Column(length=4096) String pushToken;
    @Column(nullable=false) boolean staff;
    @Column(nullable=false) boolean parent;
    @Column(nullable=false) boolean inAppEnabled=true;
    @Column(nullable=false) boolean emailEnabled=true;
    @Column(nullable=false) boolean smsEnabled=false;
    @Column(nullable=false) boolean pushEnabled=true;
    @Column(nullable=false) boolean whatsappEnabled=false;
    @ElementCollection(fetch=FetchType.EAGER)
    @CollectionTable(name="notification_contact_teams",joinColumns=@JoinColumn(name="contact_id"))
    @Column(name="team_id",nullable=false) Set<UUID> teamIds=new HashSet<>();
    @ElementCollection(fetch=FetchType.EAGER)
    @CollectionTable(name="notification_contact_players",joinColumns=@JoinColumn(name="contact_id"))
    @Column(name="player_id",nullable=false) Set<UUID> playerIds=new HashSet<>();
    protected NotificationContact() {}
    boolean enabled(NotificationChannel channel) {
        return switch(channel) { case IN_APP -> inAppEnabled; case EMAIL -> emailEnabled; case SMS -> smsEnabled; case PUSH -> pushEnabled; case WHATSAPP -> whatsappEnabled; };
    }
}
