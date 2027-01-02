# Smart Football Academy backend

French backend report: [PDF](docs/rapport/Rapport_Backend.pdf), [editable Word document](docs/rapport/Rapport_Backend.docx), [Markdown source](docs/rapport/Rapport_Backend.md). The current `clean verify` campaign passes 186 tests (one Testcontainers test skipped when Docker is unavailable); measured JUnit results and JaCoCo line coverage per module are in [validation-results.json](docs/rapport/validation-results.json) and can be refreshed with `python scripts/validation_summary.py`. Remaining integration work is documented in the report and the [requirements coverage matrix](docs/requirements-coverage.md).

Implementation follows the supplied **cahier_des_charges (2) (2).pdf**, particularly sections 4–7 and 9. See the [requirements coverage matrix](docs/requirements-coverage.md) for the original backend delivery. The [project README](../README.md) covers the connected Angular and Ionic clients.

Java 21, Spring Boot, PostgreSQL/Flyway, Keycloak JWTs, RabbitMQ transactional outboxes, Redis and MinIO are used throughout. Every application has a runnable main class, validated request DTOs, scoped authorization, versioned updates and health/Prometheus endpoints.

The clients use `/auth/config` and `/auth/me` for session setup, and Keycloak for account sign-in, registration, recovery and OTP. See the [authentication contract](docs/frontend-integration.md) for the user fields and onboarding states.

## Run locally

Install Java 21, Python 3 and Docker Desktop, then run from `backend/`:

```powershell
python scripts/configure_local.py
.\mvnw.cmd clean verify
docker compose --env-file .env up --build -d
```

On Linux/macOS, use `sh mvnw clean verify`. The wrapper downloads the pinned Maven distribution. PostgreSQL integration tests use an isolated Testcontainers database when Docker is available; their skipped status is explicit when it is unavailable.

Object storage is built from the pinned [MinIO source release](https://github.com/minio/minio/releases/tag/RELEASE.2025-10-15T17-29-55Z) using `config/minio.Dockerfile`. The first build downloads Go modules and takes a few minutes; subsequent builds reuse the Docker cache.

`configure_local.py` generates independent database passwords, storage/broker credentials, the Keycloak service-account secret and a 32-byte medical encryption key. It preserves an existing `.env`. The committed `.env.example` contains placeholders, not deployment credentials. Back up the medical key with the encrypted database: changing it without a migration prevents old clinical records from being decrypted.

The older infrastructure stack under `devops/docker/` also reads credentials from the environment. From the repository root, pass `--env-file backend/.env` when running it. For existing volumes, use the credentials already provisioned in those volumes.

Default development addresses:

| Component | Address |
| --- | --- |
| Web application | `http://localhost:4200` |
| Ionic browser application | `http://localhost:8100` |
| Gateway | `http://localhost:8080` |
| OIDC discovery/config | `http://localhost:8080/api/v1/auth/config` |
| Keycloak | `http://localhost:8081` |
| MinIO API / console | `http://localhost:9000` / `http://localhost:9001` |
| Mailpit | `http://localhost:8025` |
| RabbitMQ console | `http://localhost:15672` |

The Compose file publishes application APIs through the gateway. The browser clients forward `/api/` to it on the Compose network. Individual `*_PUBLISH_PORT` variables allow the supporting services to coexist with other projects. `KEYCLOAK_PUBLIC_URL` determines the issuer returned to clients, while services use a separate internal JWK endpoint. `MINIO_PUBLIC_URL` must be reachable from the browser for signed upload and playback URLs. Compose initializes the private `sfa-videos` and `sfa-documents` buckets and uses `CORS_ALLOWED_ORIGINS` for storage and the gateway. Document ingestion needs ClamAV to finish its initial signature download.

Keycloak imports the realm on first startup. On an existing realm, update the `sfa-frontend` and `sfa-mobile` redirect URIs, post-logout redirects and web origins from [the realm configuration](config/keycloak-realm.json) in the admin console. On a hosted deployment, use the HTTPS client origins and update CORS and Keycloak settings accordingly.

The `smart-football` login theme is mounted from `config/themes` and selected in the realm import. For an existing realm, recreate the Keycloak container to load the theme, then choose `smart-football` under **Realm settings → Themes → Login theme** and save. Deploy the same theme directory to `/opt/keycloak/themes/smart-football` on a hosted Keycloak instance.

## Identity and onboarding

Use Keycloak Authorization Code + PKCE (`S256`) with `sfa-frontend` or `sfa-mobile`. Password storage, registration, verification, password recovery, OTP setup and account sessions remain in Keycloak. Email login is enabled; a verified phone number can be used as the account username for phone login. The imported development realm includes staff OTP enforcement, brute-force protection, 15-minute access tokens, refresh rotation and a backend audience mapper. It grants no academy permissions through public registration.

Bootstrap the first academy administrator through the Keycloak admin console using the credentials in `.env`. Create/verify the account, assign `ADMIN`, set an academy UUID in the protected `academy_id` attribute, and complete OTP enrollment. Academy/team/player scope attributes are editable only by Keycloak administrators/service accounts. Use a real, unique UUID for each academy.

Subsequent administrators can create a 72-hour invitation with `POST /api/v1/invitations`. The opaque acceptance path is returned once; distribute it through your approved channel. The recipient signs in with the matching verified email and POSTs to that path. Acceptance uses the configured Keycloak service account, sets the authorized role and full team/player scope, and logs out prior sessions. Sign in again afterward to obtain refreshed claims. Invitation tokens are hashed at rest, expire, can be revoked and are single-use across identities. No unconfigured identity provider is treated as successful provisioning.

Verified tokens must contain `aud: sfa-gateway`, `academy_id`, realm roles and appropriate `team_ids`/`player_ids`. Staff also need `acr: 2` or an OTP/MFA `amr` claim. Do not derive scope from client-supplied identity headers. A parent who preregisters a child can access the local application through its guardian relation; before billing or medical access, the administrator must also grant that child in the parent's protected identity scope, normally through an invitation. Staff/team reassignment requires refreshing the corresponding Keycloak scope.

## Services and API contracts

The supplied PDF defines seven domain deployments plus the gateway. The original `player-service` Maven directory is retained as an internal library embedded in `academy-service`; an optional standalone `*-exec.jar` remains available for compatibility with the repository scaffold. The default compose topology deploys exactly seven domain services. Academy/player data share `academy_db`; clinical and financial data use separate databases and logins.

| Deployment | API roots | Module documentation |
| --- | --- | --- |
| Academy + player library | `/branches`, `/facilities`, `/coaches`, `/teams`, `/players`, `/player-preregistrations`, `/evaluation-criteria`, `/seasons`, `/settings`, `/invitations`, `/auth` | [Academy](services/academy-service/README.md), [Players](services/player-service/README.md) |
| Training and matches | `/trainings`, `/matches`, `/exercises` | [Training](services/training-match-service/README.md) |
| Medical | `/medical/players/{playerId}` | [Medical](services/medical-service/README.md) |
| Payments | `/payments`, `/payment-webhooks/youcanpay/{academyId}` | [Payments](services/payment-service/README.md) |
| Notifications | `/notifications`, `/announcements` | [Notifications](services/notification-service/README.md) |
| Video | `/videos` | [Video](services/video-service/README.md) |
| Analytics | `/analytics` | [Analytics](services/analytics-service/README.md) |

All roots above have prefix `/api/v1`. Each service publishes authenticated OpenAPI JSON at `/v3/api-docs`; the gateway exposes these at `/api/v1/openapi/{academy,training,medical,payment,notification,video,analytics}`. Lists use Spring pagination (`page`, `size`, `sort`); IDs are UUIDs, dates ISO 8601, money decimal MAD, and versions must be supplied for updates. The client mock IDs/display labels are not backend wire contracts.

Player and payment lists export actual PDF or XLSX through `/players/export?format=pdf|xlsx` and `/payments/export?format=pdf|xlsx`. Existing read scopes still apply. Exports are bounded to 5,000 rows; filter larger lists. PDF embeds licensed Noto fonts, including shaped Arabic; spreadsheet values remain text and cannot become injected formulas. Financial receipts have their own paid-invoice endpoint. Attendance exports are available at `/trainings/{id}/attendance/export`, and reviewed analytics reports at `/analytics/reports/{id}/export`. `/dashboard` combines scoped local counts with domain summaries; unavailable dependencies are reported explicitly rather than replaced with invented totals.

## Persistence, delivery and operations

An analysis the worker has not answered within two hours (`sfa.analysis.result-timeout`) is marked `FAILED` so it can be requested again; a late successful result still completes it.

Each service migrates its own schema. Hibernate tenant discrimination and a guarded repository scope direct-ID reads; PostgreSQL additionally enforces row policies using the authenticated connection context. Runtime database users are separate, non-superuser and non-`BYPASSRLS`. Do not replace them with the PostgreSQL superuser. `tenant_registry` contains only academy identifiers and lets scheduled workers enter each tenant explicitly.

Domain changes and their outbox event commit together. The dispatcher waits for broker confirmation and retries with backoff. An event that no queue subscribes to is retried eight times (about 20 minutes) and then closed; bind the consumer queue before relying on a new event type. Delivery is at least once; consumers deduplicate event IDs. Durable dead-letter queues retain rejected messages for inspection and replay after correction. No failed/unconfigured provider is recorded as successful delivery. SMTP itself cannot guarantee exactly-once delivery after a process crash; notification provider bridges receive a stable `Idempotency-Key`.

Unauthenticated public API access is limited to liveness/readiness, OIDC configuration and signature-verified payment callbacks. Metrics require an administrator token; configure monitoring accordingly. Gateway quotas use Redis with keys derived from verified principal/academy and restricted CORS origins. Health responses omit private details. Medical/video access is audited, detailed medical data is encrypted, consent revocation blocks new video access/analysis, and retention settings propagate through durable events.

For development without compose, override the module datasource credentials and supporting service URLs. Default native ports are academy `8091`, optional player `8082`, training `8083`, video `8084`, analytics `8085`, notification `8086`, medical `8087`, payment `8088`. Containers use `SERVER_PORT=8080`. Existing files under `devops/` were deliberately preserved; deployments using those older templates must supply the new modules, environment variables and matching service ports from this backend configuration.

## Integration boundaries

Provide real YouCan Pay keys and a reachable HTTPS callback, API-Football key, and configured HTTPS push/SMS/WhatsApp bridges to exercise external delivery. Read each module's exact contract and provider limitations. The Keycloak provisioning service account is configured by the backend realm import. The separate Python AI team must implement the documented versioned request/result queues: no fabricated statistics or AI processing are supplied by this backend.

See [requirements coverage](docs/requirements-coverage.md) for implemented behavior, validation and acceptance work that needs the complete deployed system. This source implementation does not certify the PDF's latency, uptime, GPU accuracy, legal or coverage targets without their respective measurements and integration acceptance.
