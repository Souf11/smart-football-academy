-- Membership collection rows inherit the owning contact's academy. Protect them even
-- for direct SQL access by the runtime role; ordinary Hibernate joins already scope owners.
alter table notification_contact_teams enable row level security;
alter table notification_contact_teams force row level security;
create policy contact_team_academy_isolation on notification_contact_teams
    using (exists (
        select 1 from notification_contacts contact
        where contact.id = notification_contact_teams.contact_id
          and contact.academy_id = nullif(current_setting('app.academy_id', true), '')::uuid
    ))
    with check (exists (
        select 1 from notification_contacts contact
        where contact.id = notification_contact_teams.contact_id
          and contact.academy_id = nullif(current_setting('app.academy_id', true), '')::uuid
    ));
alter table notification_contact_players enable row level security;
alter table notification_contact_players force row level security;
create policy contact_player_academy_isolation on notification_contact_players
    using (exists (
        select 1 from notification_contacts contact
        where contact.id = notification_contact_players.contact_id
          and contact.academy_id = nullif(current_setting('app.academy_id', true), '')::uuid
    ))
    with check (exists (
        select 1 from notification_contacts contact
        where contact.id = notification_contact_players.contact_id
          and contact.academy_id = nullif(current_setting('app.academy_id', true), '')::uuid
    ));
