#!/bin/sh
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<'SQL'
\getenv academy_password SFA_ACADEMY_PASSWORD
CREATE ROLE sfa_academy LOGIN PASSWORD :'academy_password' NOSUPERUSER NOBYPASSRLS;
CREATE DATABASE academy_db OWNER sfa_academy;
REVOKE ALL ON DATABASE academy_db FROM PUBLIC;
GRANT CONNECT ON DATABASE academy_db TO sfa_academy;
\getenv training_password SFA_TRAINING_PASSWORD
CREATE ROLE sfa_training LOGIN PASSWORD :'training_password' NOSUPERUSER NOBYPASSRLS;
CREATE DATABASE training_match_db OWNER sfa_training;
REVOKE ALL ON DATABASE training_match_db FROM PUBLIC;
GRANT CONNECT ON DATABASE training_match_db TO sfa_training;
\getenv video_password SFA_VIDEO_PASSWORD
CREATE ROLE sfa_video LOGIN PASSWORD :'video_password' NOSUPERUSER NOBYPASSRLS;
CREATE DATABASE video_db OWNER sfa_video;
REVOKE ALL ON DATABASE video_db FROM PUBLIC;
GRANT CONNECT ON DATABASE video_db TO sfa_video;
\getenv analytics_password SFA_ANALYTICS_PASSWORD
CREATE ROLE sfa_analytics LOGIN PASSWORD :'analytics_password' NOSUPERUSER NOBYPASSRLS;
CREATE DATABASE analytics_db OWNER sfa_analytics;
REVOKE ALL ON DATABASE analytics_db FROM PUBLIC;
GRANT CONNECT ON DATABASE analytics_db TO sfa_analytics;
\getenv notification_password SFA_NOTIFICATION_PASSWORD
CREATE ROLE sfa_notification LOGIN PASSWORD :'notification_password' NOSUPERUSER NOBYPASSRLS;
CREATE DATABASE notification_db OWNER sfa_notification;
REVOKE ALL ON DATABASE notification_db FROM PUBLIC;
GRANT CONNECT ON DATABASE notification_db TO sfa_notification;
\getenv medical_password SFA_MEDICAL_PASSWORD
CREATE ROLE sfa_medical LOGIN PASSWORD :'medical_password' NOSUPERUSER NOBYPASSRLS;
CREATE DATABASE medical_db OWNER sfa_medical;
REVOKE ALL ON DATABASE medical_db FROM PUBLIC;
GRANT CONNECT ON DATABASE medical_db TO sfa_medical;
\getenv payment_password SFA_PAYMENT_PASSWORD
CREATE ROLE sfa_payment LOGIN PASSWORD :'payment_password' NOSUPERUSER NOBYPASSRLS;
CREATE DATABASE payment_db OWNER sfa_payment;
REVOKE ALL ON DATABASE payment_db FROM PUBLIC;
GRANT CONNECT ON DATABASE payment_db TO sfa_payment;
\getenv keycloak_password SFA_KEYCLOAK_PASSWORD
CREATE ROLE sfa_keycloak LOGIN PASSWORD :'keycloak_password' NOSUPERUSER NOBYPASSRLS;
CREATE DATABASE keycloak_db OWNER sfa_keycloak;
REVOKE ALL ON DATABASE keycloak_db FROM PUBLIC;
GRANT CONNECT ON DATABASE keycloak_db TO sfa_keycloak;
SQL
