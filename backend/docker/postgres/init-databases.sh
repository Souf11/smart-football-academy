#!/bin/sh
set -eu
# Separate owner credentials; each application can access only its own database.
create_database() {
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    --set=db_user="$1" --set=db_name="$2" --set=db_password="$3" <<'SQL'
CREATE ROLE :"db_user" LOGIN PASSWORD :'db_password';
CREATE DATABASE :"db_name" OWNER :"db_user";
REVOKE CONNECT ON DATABASE :"db_name" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"db_name" TO :"db_user";
SQL
}
create_database academy_user academy_db "$ACADEMY_DB_PASSWORD"
create_database player_user player_db "$PLAYER_DB_PASSWORD"
create_database training_user training_match_db "$TRAINING_DB_PASSWORD"
create_database video_user video_db "$VIDEO_DB_PASSWORD"
create_database analytics_user analytics_db "$ANALYTICS_DB_PASSWORD"
create_database notification_user notification_db "$NOTIFICATION_DB_PASSWORD"
