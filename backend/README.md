# Backend foundation

Java 21, Spring Boot 3.5 and Spring Cloud Gateway backend with PostgreSQL and Keycloak.
The seven business domains in the project PDF have basic API implementations. Deployment
retains a separate player-service for compatibility: **eight business services plus the
API gateway, or nine Java applications**. This deployment split is not an exact seven-service match.

Implemented scope includes academy/team/player profiles, scheduling, video metadata,
manual metrics, an inbox, basic medical records and manual payment records.
Frontend/mobile application code and the complete product specification remain separate work.

## Start the local stack

Requires Docker with Compose and Python 3; host Java/Maven is unnecessary for this path.
From the repository root:

```sh
cd backend
python scripts/init_local.py
docker compose up -d --build
python scripts/sync_identity.py
python scripts/smoke.py
python scripts/check_login.py
```

Compose builds all nine applications from source. `sync_identity.py` waits for Keycloak
and upserts managed clients, roles, membership attributes and token settings without deleting
human users. Run it after updating this checkout, including when reusing an existing realm volume.
The smoke and login checks use only the Python standard library and temporary identities.

`init_local.py` adds missing values to the Git-ignored `.env`, preserving existing credentials.
The idempotent `database-bootstrap` job creates missing service databases/owners on existing
PostgreSQL volumes too. Neither helper rotates existing database passwords: changing `.env`
alone does not change credentials already stored in PostgreSQL.
`docker compose down` stops the stack while preserving named volumes.

This backend-only Compose stack is separate from the teammate's [DevOps scaffold](../devops/).
Its Helm/infrastructure files were not changed; do not mix their URLs, credentials or realm imports.

## Local addresses

Published ports bind to `127.0.0.1`; application containers listen on 8080.

| Service | Host port | Database / owner | `.env` password key |
| --- | --- | --- | --- |
| API gateway | 19080 | None | None |
| Academy | 19081 | `academy_db` / `academy_user` | `ACADEMY_DB_PASSWORD` |
| Player | 19082 | `player_db` / `player_user` | `PLAYER_DB_PASSWORD` |
| Training/match | 19083 | `training_match_db` / `training_user` | `TRAINING_DB_PASSWORD` |
| Video | 19084 | `video_db` / `video_user` | `VIDEO_DB_PASSWORD` |
| Analytics | 19085 | `analytics_db` / `analytics_user` | `ANALYTICS_DB_PASSWORD` |
| Notification | 19086 | `notification_db` / `notification_user` | `NOTIFICATION_DB_PASSWORD` |
| Medical | 19087 | `medical_db` / `medical_user` | `MEDICAL_DB_PASSWORD` |
| Payment | 19088 | `payment_db` / `payment_user` | `PAYMENT_DB_PASSWORD` |
| Keycloak | 19090 | Local identity administration | `KEYCLOAK_ADMIN_PASSWORD` |
| PostgreSQL | 19032 | Separate database/credentials per business service | `POSTGRES_PASSWORD` |

Use [the gateway](http://127.0.0.1:19080) for API requests. All eight business services expose
`/swagger-ui/index.html` and `/v3/api-docs` directly, for example
[Academy Swagger](http://127.0.0.1:19081/swagger-ui/index.html). The gateway has no aggregated Swagger UI.
All nine applications expose public `/actuator/health`; other management endpoints require ADMIN.

## Authentication and assignments

Realm issuer: `http://localhost:19090/realms/smart-football-realm`.
Gateway and business services independently validate JWT signature, issuer, expiry, subject
and the `sfa-backend` audience. Send `Authorization: Bearer <access-token>`.
Roles are `ADMIN`, `COACH`, `ANALYST`, `MEDICAL_STAFF`, `PLAYER` and `PARENT`.
Team/player permissions use administrator-managed UUID claims `team_ids` and `player_ids`.

Access tokens last 120 seconds. Obtain a new token through refresh or login after an assignment
change; existing tokens retain their issued claims until they expire. No permanent demo users
are imported. Local bootstrap-console credentials are in `.env`.

| Client | Local callbacks/origins | Login flow |
| --- | --- | --- |
| `sfa-frontend` | `localhost:4200` / `127.0.0.1:4200` | Public Authorization Code with required S256 PKCE |
| `sfa-mobile` | `localhost:8100` / `127.0.0.1:8100`; `com.smartfootball.app:/oauth2redirect` | Public Authorization Code with required S256 PKCE |
| `sfa-backend-dev` | Backend checks only | Local password grant |

Password and implicit grants are disabled for the frontend/mobile clients. These are working
identity configurations, not built frontend/native applications. `check_login.py` verifies
browser login, required PKCE, wrong-verifier rejection and authenticated gateway access.

Assignment APIs are relative to `/api/v1`; they do not create users or assign realm roles.

| Endpoint | Access / representation |
| --- | --- |
| `GET /access/me` | Any authenticated subject; claims from the current token |
| `GET /access/users/{UUID}/assignments` | ADMIN; current stored assignments |
| `PUT /access/users/{UUID}/assignments` | ADMIN; replace `{ "teamIds": [...], "playerIds": [...] }` |

Each assignment array accepts up to 100 UUIDs. References must exist and be active; a player's
team must also be active. Updates preserve names, email and unrelated identity attributes.
Responses contain only `subject`, `teamIds` and `playerIds`, without profile PII or credentials.
Application assignment calls use the `sfa-identity-admin` service account and
`IDENTITY_ADMIN_CLIENT_SECRET`, rather than the bootstrap administrator's password.

## API contract

All paths below are relative to `/api/v1`. Profile/schedule CRUD means collection and item GET,
POST, PUT and DELETE. GET/PUT/PATCH return 200, POST creates return 201, and DELETE returns 204.

| Service | Paths / operations | Access |
| --- | --- | --- |
| Academy | `/academies`, `/teams`: CRUD and restore | Read: ADMIN or assigned COACH/ANALYST/MEDICAL_STAFF; write: ADMIN |
| Player | `/players`: CRUD and restore | Roster: ADMIN or assigned COACH/MEDICAL_STAFF; write: ADMIN/assigned COACH; item read also linked PLAYER/PARENT |
| Training/match | `/training-sessions`, `/matches`: CRUD | ADMIN or assigned COACH |
| Video | `/videos`: collection GET, POST | Read: ADMIN/assigned COACH/ANALYST; write: ADMIN/assigned COACH |
| Analytics | `/analytics`: collection GET, POST | Read: ADMIN/assigned COACH/ANALYST; write: ADMIN/assigned ANALYST |
| Notification | `/notifications`: collection GET, POST | Own inbox for any authenticated subject; POST ADMIN |
| Medical | `/medical-records`: collection/item GET, POST | Create: assigned MEDICAL_STAFF; read also linked PLAYER/PARENT; ADMIN alone has no medical access |
| Payment | `/payments`: collection/item GET, POST; `PATCH /payments/{id}/status` | Manage: ADMIN; read also linked PLAYER/PARENT |

Medical staff require both the MEDICAL_STAFF role and the matching team claim, even when also ADMIN.
Coaches/analysts cannot read medical records through their ordinary roles. New medical/payment
records verify an active player and matching team. Existing records remain available as history.
Payments are manual MAD records, initially PENDING; PATCH accepts PENDING, PAID or CANCELLED.
They do not charge a card, connect to a payment provider or reconcile a real payment.

Every collection response is `{content, page, size, totalElements, totalPages}`.
Pagination is zero-based, defaults to `page=0&size=20`, requires `1 <= size <= 100`, and rejects
`page * size > 2147483647` before JPA queries. Teams accept optional `academyId`.
Non-ADMIN player/schedule rosters require an assigned `teamId`; video/analytics always require it.
Medical/payment collections require both `playerId` and `teamId`; linked families have no general roster access.
Notification GET derives the inbox from the authenticated subject, not a recipient query parameter.

## Archive and restore

DELETE on academies, teams and players archives records without destroying their IDs.
Their item GET retains history and returns `archived`; collections show active records by default.
Use `includeArchived=true` for history within the same role/team scope.
`POST /academies/{id}/restore`, `/teams/{id}/restore` and `/players/{id}/restore` return 200.
Academy/team restore requires ADMIN; player restore also allows the assigned COACH.

An academy with active teams cannot be archived (409). Archive its teams first.
Creating/restoring a team requires an active academy; restoring a player requires an active team.
PUT on an archived academy/team/player returns 409 until restored. New players/schedules require
an active team, while existing unarchived player profiles and existing schedules remain editable
when their team is archived. Team `academyId` and player/schedule `teamId` remain immutable.
No cross-database cascade removes historical metadata, medical records or payment records.

| Request | Fields |
| --- | --- |
| Academy | `name`, `city` |
| Team | `academyId`, `name`, `category` (U9-U19), `season` (`YYYY-YYYY`) |
| Player | `teamId`, `firstName`, `lastName`, `dateOfBirth`, `position`, `dominantFoot` |
| Training/match | `teamId`, `title`, `startsAt`, `durationMinutes`, `location`; `opponent` only for matches |
| Video | `teamId`, `title`, `objectKey` |
| Analytics | `teamId`, `metric`, `value`, `recordedAt` |
| Notification | `recipientSubject`, `title`, `message` |
| Medical | `playerId`, `teamId`, `recordedOn`, `summary` |
| Payment | `playerId`, `teamId`, `amount`, `dueDate`; status PATCH: `status` |

Dates use ISO 8601; timestamps include an offset. Swagger documents exact limits and enums.
Errors use ProblemDetail: invalid input 400, authentication/access 401/403, missing records 404,
archived/conflicting state 409, and unavailable or invalid reference responses 503.
A missing player-team reference returns 422; a missing schedule-team reference returns 400.

## Build, checks and remaining scope

With JDK 21 or newer, run `.\mvnw.cmd clean verify` from `backend` on Windows, or
`sh ./mvnw clean verify` on Linux/macOS. The wrapper downloads Maven. Business services use
Flyway migrations and Hibernate schema validation; PostgreSQL integration tests use Testcontainers.
For host launches, export `SERVER_PORT`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` and any reference-service
URLs from the table/Compose file; Java does not automatically load `.env`. JWT overrides are
`JWT_ISSUER_URI`, `JWT_JWK_SET_URI` and `JWT_AUDIENCE`.

Smoke data is synthetic. Checks remove temporary identities and disposable clients; archive fixtures
retain academy/team/player history, and append-only video/metric/inbox/medical/payment fixtures remain.
No real files, clinical analysis, charges or external messages are produced.

Attendance, offline synchronization, complete medical workflows, payment processing, media uploads,
AI analysis, advanced reports, external mail/SMS/push delivery and RabbitMQ/outbox processing remain
future MVP work. Basic medical/payment records are implemented; clinical AI and provider integrations are not.
