# Backend starter

Java 21, Spring Boot 3.5 and Spring Cloud Gateway foundation for seven services.
This is a working backend starter, not the full football-academy specification.
It provides academy/team/player CRUD, scheduling, video metadata, manually entered metrics and an inbox.
AI, media upload/storage, mail/SMS/push delivery, RabbitMQ/outbox processing, medical records,
payments and attendance are outside this implementation.

## Run the local backend

From the repository root, enter `backend`. Requires Docker with Compose and Python 3;
host Java/Maven is unnecessary for the Docker path.

```sh
cd backend
python scripts/init_local.py
docker compose up -d --build
python scripts/smoke.py
```

Compose discovers [compose.yml](compose.yml), builds the seven application images from source
with Java 21/Maven stages, and starts PostgreSQL and Keycloak.
This backend-only stack is separate from the DevOps teammate's [infrastructure scaffold](../devops/);
do not combine their service URLs, credentials or realm imports.
The smoke script waits for startup, then checks real tokens, CRUD, role/team restrictions,
inbox isolation and invalid requests. It needs only the Python standard library.

The initializer creates a Git-ignored `.env` with random credentials and preserves an existing file.
PostgreSQL initializes database users/passwords only when its data volume is empty:
editing `.env` does not rotate credentials already stored in PostgreSQL.
`docker compose down` stops the stack and preserves its named data volumes.

Smoke tests create fake `smoke-*` fixtures. They clean up their temporary Keycloak users/client
and mutable schedule/player/team/academy records. Three labeled video/metric/inbox records remain,
because those starter APIs expose no deletion. No real media, analysis or external messages are produced.

## Local addresses

All published ports bind to `127.0.0.1`; container applications listen on 8080.

| Service | Host port | Database / owner |
| --- | --- | --- |
| API gateway | 19080 | — |
| Academy | 19081 | `academy_db` / `academy_user` |
| Player | 19082 | `player_db` / `player_user` |
| Training/match | 19083 | `training_match_db` / `training_user` |
| Video | 19084 | `video_db` / `video_user` |
| Analytics | 19085 | `analytics_db` / `analytics_user` |
| Notification | 19086 | `notification_db` / `notification_user` |
| Keycloak | 19090 | Local realm and identity administration |
| PostgreSQL | 19032 | Separate database and credentials per domain service |

Use [the gateway](http://localhost:19080) for API requests.
Each domain service exposes `/swagger-ui/index.html` and `/v3/api-docs` directly,
for example [Academy Swagger](http://localhost:19081/swagger-ui/index.html).
There is no aggregated Swagger UI at the gateway.
All seven applications expose public `/actuator/health`; other management endpoints require ADMIN.

## Authentication and assignments

The local realm is `smart-football-realm` at
`http://localhost:19090/realms/smart-football-realm`.
Gateway and domain services independently validate JWT signature, issuer, expiry, subject and
the `sfa-backend` audience. API calls use `Authorization: Bearer <access-token>`.

Realm roles are `ADMIN`, `COACH`, `ANALYST`, `PLAYER` and `PARENT`.
Only identity administrators manage the multivalued UUID attributes `team_ids` and `player_ids`;
the realm maps them to trusted token claims. Creating API records does not update these assignments.
ADMIN can operate across teams. Other roles need their assigned team/player claims as specified below.
No permanent demo users are imported; the smoke script creates temporary identities.
Keycloak bootstrap-console credentials are generated in `.env`.

The public `sfa-backend-dev` client enables the password grant only for local backend tests.
It has no browser login flow. Real frontend/mobile clients should use separate clients with
Authorization Code + PKCE when those applications are implemented.

## Starter API contract

All paths below are relative to `/api/v1`. “CRUD” means GET collection, GET `/{id}`,
POST collection, PUT `/{id}` and DELETE `/{id}`.
Successful GET/PUT return 200, POST returns 201, and DELETE returns 204.

| Owner | Paths and operations | Access |
| --- | --- | --- |
| Gateway | Routes the paths below without changing their prefixes | Valid bearer token |
| Academy | `/academies` CRUD | List/write: ADMIN. Item read: ADMIN or COACH with a team in that academy |
| Academy | `/teams` CRUD | Read: ADMIN or assigned COACH. Write: ADMIN |
| Player | `/players` CRUD | List/write: ADMIN or assigned COACH. Item read also permits linked PLAYER/PARENT |
| Training/match | `/training-sessions`, `/matches` CRUD | ADMIN or assigned COACH |
| Video | `/videos` GET collection, POST | Read: ADMIN/assigned COACH/ANALYST. Write: ADMIN/assigned COACH |
| Analytics | `/analytics` GET collection, POST | Read: ADMIN/assigned COACH/ANALYST. Write: ADMIN/assigned ANALYST |
| Notification | `/notifications` GET collection, POST | GET: any authenticated subject's own inbox. POST: ADMIN |

Notification GET derives its recipient from the token subject; caller-supplied recipient filters
cannot select another inbox. Notification POST stores an inbox record without sending anything.
Video records reference an `objectKey`; they do not upload or verify an object.
Analytics stores submitted metric summaries without computing AI results.

Collection queries use zero-based `page=0`, default `size=20`, and a maximum size of 100.
Teams accept optional `academyId`. Player/schedule lists require `teamId` for coaches;
ADMIN may omit it. Video/analytics lists always require `teamId`.
Academy/player/schedule pages contain `content`; video/analytics/inbox pages contain `items`.
Both include `page`, `size`, `totalElements` and `totalPages`.

| POST/PUT resource | Request fields |
| --- | --- |
| Academy | `name`, `city` |
| Team | `academyId`, `name`, `category` (U9–U19), `season` (`YYYY-YYYY`) |
| Player | `teamId`, `firstName`, `lastName`, `dateOfBirth`, `position`, `dominantFoot` |
| Training/match | `teamId`, `title`, `startsAt`, `durationMinutes`, `location`; `opponent` required only for matches |
| Video | `teamId`, `title`, `objectKey` |
| Analytics | `teamId`, `metric`, `value` (decimal), `recordedAt` |
| Notification | `recipientSubject`, `title`, `message` |

Dates use ISO 8601; timestamps include an offset. Swagger lists exact limits and enum values.
Invalid input returns 400; authentication/access failures return 401/403; missing records return 404.
PUT cannot change a team's `academyId` or a player's/scheduled activity's `teamId`.
Team/player changes return 409; schedule team changes return 400.
An academy containing teams cannot be deleted (409). Missing player-team references return 422;
missing schedule-team references return 400, and unavailable reference services return 503.
There are no cross-database cascades: deleting a team does not clean records in other services.

## Build or run with host Java

Set `JAVA_HOME` to JDK 21 or newer. From `backend`, run `.\mvnw.cmd clean verify` on Windows
or `sh ./mvnw clean verify` on Linux/macOS. The wrapper downloads Maven; no global install is needed.
Domain services use Flyway migrations followed by Hibernate schema validation, not automatic schema creation.

For host-run applications, set `SERVER_PORT` to the appropriate port in the table; all default to 8080.
Compose reads `.env`; Java processes launched outside Compose do not load it automatically.
Export `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` as needed. Defaults use the table's database/user
at `jdbc:postgresql://localhost:19032/<database>`; passwords have no default.
Set `DB_PASSWORD` to that service's `.env` value: `ACADEMY_DB_PASSWORD`, `PLAYER_DB_PASSWORD`,
`TRAINING_DB_PASSWORD`, `VIDEO_DB_PASSWORD`, `ANALYTICS_DB_PASSWORD` or `NOTIFICATION_DB_PASSWORD`.
JWT overrides are `JWT_ISSUER_URI`, `JWT_JWK_SET_URI`, and `JWT_AUDIENCE`; host defaults target local Keycloak.
`ACADEMY_SERVICE_URL` defaults to `http://localhost:19081` for player/schedule reference checks.
The gateway's service URL variables are configured in its `application.yml`.
