create table training_sessions (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null, team_id uuid not null, facility_id uuid,
    title varchar(160) not null, location varchar(200) not null,
    starts_at timestamp with time zone not null, ends_at timestamp with time zone not null,
    status varchar(32) not null,
    constraint ck_training_interval check (ends_at > starts_at),
    constraint ck_training_status check (status in ('SCHEDULED','COMPLETED','CANCELLED'))
);
create index ix_training_team_start on training_sessions(team_id, starts_at);
create table training_drills (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null, session_id uuid references training_sessions(id),
    title varchar(160) not null, instructions varchar(4000) not null,
    duration_minutes integer not null check (duration_minutes between 1 and 240), sequence integer not null check (sequence >= 0), tactical_diagram varchar(12000)
);
create index ix_drills_session on training_drills(session_id);
create table training_attendance (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null, session_id uuid not null references training_sessions(id), player_id uuid not null,
    status varchar(32) not null check (status in ('PRESENT','ABSENT','LATE','INJURED')), note varchar(500), recorded_by varchar(255) not null,
    constraint uq_attendance_player unique(session_id, player_id)
);
create table match_fixtures (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null, team_id uuid not null,
    competition varchar(160) not null, home_team varchar(160) not null, away_team varchar(160) not null, venue varchar(200) not null,
    home boolean not null, starts_at timestamp with time zone not null, ends_at timestamp with time zone not null,
    status varchar(32) not null, convocation_published boolean not null, score_home integer, score_away integer,
    formation varchar(32),
    constraint ck_match_interval check (ends_at > starts_at),
    constraint ck_match_status check (status in ('SCHEDULED','COMPLETED','CANCELLED')),
    constraint ck_match_scores check ((score_home is null and score_away is null and status <> 'COMPLETED') or (score_home is not null and score_away is not null and score_home between 0 and 99 and score_away between 0 and 99 and status = 'COMPLETED'))
);
create index ix_match_team_start on match_fixtures(team_id, starts_at);
create table match_convocations (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null, match_id uuid not null references match_fixtures(id), player_id uuid not null,
    status varchar(32) not null check (status in ('PENDING','CONFIRMED','UNAVAILABLE')),
    constraint uq_convocation_player unique(match_id, player_id)
);
create table match_lineup (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null, match_id uuid not null references match_fixtures(id), player_id uuid not null,
    jersey_number integer not null check (jersey_number between 1 and 99),
    x double precision not null check (x between 0 and 100), y double precision not null check (y between 0 and 100),
    goalkeeper boolean not null, captain boolean not null,
    constraint uq_lineup_player unique(match_id, player_id), constraint uq_lineup_jersey unique(match_id, jersey_number)
);
create table attendance_operations (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null,
    operation_id uuid not null, session_id uuid not null references training_sessions(id), player_id uuid not null,
    expected_version bigint not null, result_version bigint not null, result_updated_at timestamp with time zone not null, status varchar(32) not null, note varchar(500), recorded_by varchar(255) not null,
    constraint uq_attendance_operation unique(academy_id,operation_id)
);
create table match_performances (
    id uuid primary key, academy_id uuid not null, version bigint not null, created_at timestamp with time zone not null, updated_at timestamp with time zone not null,
    match_id uuid not null references match_fixtures(id), player_id uuid not null, goals integer not null check(goals between 0 and 99),
    minutes_played integer not null check(minutes_played between 0 and 150), constraint uq_performance_player unique(match_id,player_id)
);
