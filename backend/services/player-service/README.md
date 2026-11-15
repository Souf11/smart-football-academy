# Player domain

This module is embedded in `academy-service` in the standard deployment. Its database tables and APIs belong to the academy domain; it can also run independently for development. Dates use ISO 8601 and IDs are UUIDs. Lists return Spring Data pages (`content`, `totalElements`, `number`, `size`). Clients compose attendance and video statistics from their owning services.

| API | Access |
| --- | --- |
| `GET /api/v1/players?teamId=&category=&query=` | Admin, technical director, medical; coaches must select an assigned team |
| `POST /api/v1/players`, `DELETE /api/v1/players/{id}` | Admin |
| `GET /api/v1/players/{id}` | Admin, technical director, medical, assigned coach, player or registered guardian |
| `PUT /api/v1/players/{id}` | Admin or technical director; current `version` required |
| `GET /api/v1/players/{id}/teams` | Profile read scope; primary and additional memberships |
| `PUT/DELETE /api/v1/players/{id}/teams/{teamId}` | Admin or technical director; add/remove an additional team |
| `POST /api/v1/player-preregistrations` | Parent with a verified JWT email; creates the child and guardian binding |
| `POST /api/v1/players/{id}/approve` | Admin |
| `GET/POST /api/v1/players/{id}/guardians` | Read admin/family; create/delete admin |
| `GET/POST /api/v1/players/{id}/consents` | Read admin/family; record explicit consent as the legal family member |
| `GET /api/v1/players/teams/{teamId}/roster-ids` | Staff with the appropriate team scope |
| `GET /api/v1/players/teams/{teamId}/video-consent` | Admin or team member scope |
| `GET/POST /api/v1/players/{id}/documents` | Admin or family; POST is multipart `file`, `type`, optional `expiresOn` |
| `GET /api/v1/players/{id}/documents/{documentId}/download` | Admin or family; five minute signed URL after a clean scan |
| `GET /api/v1/player-documents/expiring?from=&to=` | Admin; range at most 366 days |
| `GET/POST /api/v1/players/{id}/measurements` | Read profile scope; write medical, technical director, assigned coach |
| `GET/POST/PUT /api/v1/evaluation-criteria` | Read staff; configure technical director |
| `GET/POST/PUT /api/v1/players/{id}/evaluations` | Read profile scope; write technical director or assigned coach |
| `POST /api/v1/players/{id}/evaluations/{evaluationId}/validate` | Technical director |

Consent purposes are `ACCOUNT`, `VIDEO_CAPTURE`, `AI_ANALYSIS`, and `PUBLIC_PROFILE`. Consents are append-only and retain actor, policy version, and timestamp. A minor's consent must be recorded by a registered guardian with the `PARENT` role. Adults record their own consent. The team video consent check fails closed for empty rosters or any missing/revoked video/AI consent.

Enrollment remains pending until administrative approval, a confirmed `payment.received` event, and account consent. Revoking account consent suspends an otherwise activated enrollment. `payment.failed` cancels an unpaid pending enrollment. The RabbitMQ consumer deduplicates event IDs in the same transaction as the enrollment update.

Documents accept PDF/JPEG/PNG content with checked signatures, at most 20 MiB. They are scanned through ClamAV's INSTREAM protocol before MinIO upload. Scanning/storage failures reject the upload. No endpoint lets callers mark an arbitrary storage key as clean. Configure `sfa.antivirus.host`/`port` (defaults `localhost:3310`), `sfa.storage.endpoint`, `access-key`, `secret-key`, and `documents-bucket` (default `sfa-documents`). Production object store encryption and key management are deployment responsibilities.

Profiles use the existing French client values for `position` and `foot`; `category` is U9–U19. Physical measurements are an append-only history. Rubrics separate technical, tactical, physical, and mental criteria, and scores cannot exceed the configured maximum. Foreign service IDs such as sessions and matches remain service references rather than cross-database foreign keys.

A player can belong to several teams. The existing `teamId` field remains the primary team; `teamIds` contains the complete distinct membership set. Additional assignments are stored separately, checked against the academy's authorized team API, and emit the same `team.assigned` event shape as primary assignments. Removal emits `team.unassigned`. Coach reads/evaluations, team-filtered lists, attendance roster IDs, and video consent checks consider both membership sources. Change a primary team through the versioned player profile; the additional-membership API does not silently replace it. Configure `sfa.academy-service-url` if the academy API differs from the existing `sfa.player-service-url` deployment endpoint.
