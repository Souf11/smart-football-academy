-- Initialize independent databases for microservices and Keycloak
CREATE DATABASE keycloak_db;
CREATE DATABASE academy_db;
CREATE DATABASE player_db;
CREATE DATABASE training_match_db;
CREATE DATABASE video_db;
CREATE DATABASE analytics_db;
CREATE DATABASE notification_db;
CREATE DATABASE mlflow_db;

GRANT ALL PRIVILEGES ON DATABASE keycloak_db TO postgres;
GRANT ALL PRIVILEGES ON DATABASE academy_db TO postgres;
GRANT ALL PRIVILEGES ON DATABASE player_db TO postgres;
GRANT ALL PRIVILEGES ON DATABASE training_match_db TO postgres;
GRANT ALL PRIVILEGES ON DATABASE video_db TO postgres;
GRANT ALL PRIVILEGES ON DATABASE analytics_db TO postgres;
GRANT ALL PRIVILEGES ON DATABASE notification_db TO postgres;
GRANT ALL PRIVILEGES ON DATABASE mlflow_db TO postgres;

