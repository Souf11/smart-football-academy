create table announcements (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null,
    operation_id uuid not null, team_id uuid, author_subject varchar(255) not null, title varchar(160) not null, body varchar(10000) not null,
    direct_recipient varchar(255), requested_channels varchar(100) not null, kind varchar(32) not null, constraint uq_announcement_operation unique(academy_id,operation_id)
);
create index ix_announcement_team on announcements(academy_id,team_id,created_at);
create table notification_contacts (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null,
    subject varchar(255) not null, email varchar(320), phone varchar(30), push_token varchar(4096), staff boolean not null, parent boolean not null,
    in_app_enabled boolean not null, email_enabled boolean not null, sms_enabled boolean not null, push_enabled boolean not null, whatsapp_enabled boolean not null,
    constraint uq_contact_subject unique(academy_id,subject)
);
create table notification_contact_teams(contact_id uuid not null references notification_contacts(id),team_id uuid not null,primary key(contact_id,team_id));
create table notification_contact_players(contact_id uuid not null references notification_contacts(id),player_id uuid not null,primary key(contact_id,player_id));
create index ix_contact_teams on notification_contact_teams(team_id);
create index ix_contact_players on notification_contact_players(player_id);
create table notification_deliveries (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null,
    announcement_id uuid not null references announcements(id), recipient_subject varchar(255) not null, destination varchar(320), channel varchar(32) not null,
    status varchar(32) not null, attempts integer not null, next_attempt_at timestamp with time zone not null, delivered_at timestamp with time zone, read_at timestamp with time zone,
    failure_reason varchar(500), constraint uq_delivery_recipient unique(announcement_id,recipient_subject,channel)
);
create index ix_delivery_inbox on notification_deliveries(academy_id,recipient_subject,channel,created_at);
create index ix_delivery_pending on notification_deliveries(academy_id,status,next_attempt_at);
