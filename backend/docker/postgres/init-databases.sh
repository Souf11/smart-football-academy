#!/bin/sh
set -eu
# Separate owner credentials; each application can access only its own database.
create_database() {
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    --set=db_user="$1" --set=db_name="$2" --set=db_password="$3" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', :'db_user', :'db_password')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = :'db_user') \gexec
SELECT format('CREATE DATABASE %I OWNER %I', :'db_name', :'db_user')
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = :'db_name') \gexec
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
create_database medical_user medical_db "$MEDICAL_DB_PASSWORD"
create_database payment_user payment_db "$PAYMENT_DB_PASSWORD"
