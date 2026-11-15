# Frontend synchronization verification — historical run

Historical run: 2026-11-15. Imported frontend commit: `b3b9d08`. The PostgreSQL check was subsequently rerun successfully after Docker resumed. Current release validation is recorded in the [backend report](rapport/Rapport_Backend.md).

Executed with Java 21:

```powershell
.\backend\mvnw.cmd -B -f backend/pom.xml clean verify
```

Result: **BUILD SUCCESS**. 125 tests discovered; 124 passed, 1 skipped, zero failures/errors.

The PostgreSQL Testcontainers check was skipped because Docker Desktop is manually paused. No current live-container or external-provider acceptance is claimed by this run. H2 migration/schema, HTTP/security/tenant, billing reference, session projection, local connection reuse and existing domain tests ran successfully. All application packages were produced.

| Module | Tests | Skipped |
| --- | ---: | ---: |
| common-library | 13 | 1 |
| academy-service | 21 | 0 |
| analytics-service | 8 | 0 |
| api-gateway | 3 | 0 |
| medical-service | 7 | 0 |
| notification-service | 14 | 0 |
| payment-service | 21 | 0 |
| player-service | 14 | 0 |
| training-match-service | 13 | 0 |
| video-service | 11 | 0 |

Frontend/mobile content matches the pulled commit; all local implementation changes remain under `backend/`. The previous backend files were preserved before fast-forwarding. See [frontend integration](frontend-integration.md) for the client handoff and existing mock-service boundary.
