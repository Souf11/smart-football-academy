# Local validation preview

Historical preview from before client integration. For the connected applications, see the [project setup instructions](../../README.md).

This document records the local preview validated on 16 November 2026, using the pulled frontend unchanged, packaged Java services, and the isolated Docker project `sfa-workspace-preview`. The user subsequently requested publication of the backend; frontend wiring remains a separate task.

| Component | Local URL |
| --- | --- |
| Web application | http://localhost:4200/connexion |
| Backend gateway liveness | http://localhost:19159/actuator/health/liveness |
| Backend OIDC configuration | http://localhost:19159/api/v1/auth/config |
| Keycloak | http://localhost:19158 |
| MinIO API / console | http://localhost:19154 / http://localhost:19155 |
| Local email inbox | http://localhost:19157 |

The frontend currently uses its existing sample accounts/data. Demo administrator: `direction@exemple.ma`; password `Academy2026!`; prototype verification code `123456`. These credentials/code belong to the browser prototype. The backend separately enforces Keycloak PKCE and actual staff TOTP.

The gateway routes to the running services on native ports `19291` (academy/player), `19283` (training), `19284` (video), `19285` (analytics), `19286` (notifications), `19287` (medical), `19288` (payments). Services bind to loopback. PostgreSQL, Redis, RabbitMQ, Keycloak, MinIO, Mailpit and ClamAV run under the isolated compose project; other projects were preserved.

Generated credentials are in ignored `backend/.env`. Process IDs and log paths for this preview are recorded in `%TEMP%/sfa-workspace-preview/services.json`. Frontend logs are `%TEMP%/sfa-frontend-preview.log`. The native launcher and logs are local preview artifacts in the temporary directory; the standard reproducible container startup remains documented in the backend README.

Verified locally:

- Frontend HTTP 200, prototype login/dashboard navigation, and actual browser screenshots.
- All seven backend domain services and the gateway report `UP`.
- Live Keycloak PKCE/TOTP, backend identity projection and authorized PostgreSQL branch/team/player create-read-delete; synthetic records and identity removed afterward.
- MinIO private bucket/object round trip with anonymous access denied; temporary test object removed.
- ClamAV responds `PONG`.
- Document download signing uses the browser-reachable storage endpoint; four focused regression tests passed and academy/player packages were rebuilt.

Private buckets `sfa-videos` and `sfa-documents` are ready. The separate AI worker and paid external providers retain the integration boundaries described in their module documentation.
