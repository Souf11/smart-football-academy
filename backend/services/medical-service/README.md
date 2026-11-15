# Medical domain

This service uses its own database. Every endpoint validates the JWT, academy scope, and role. Detailed records are available only to `MEDICAL` or a `PLAYER`/`PARENT` with a trusted player ownership claim. Administrators, technical directors, and coaches cannot read diagnoses, treatment, or rehabilitation notes.

All routes below start with `/api/v1/medical/players/{playerId}`:

| Route | Behavior |
| --- | --- |
| `GET/POST /injuries`, `GET/PUT/DELETE /injuries/{id}` | Clinical CRUD; only medical staff write; current `version` required for PUT |
| `GET/PUT /availability` | Medical write; technical director, family, or assigned coach can read the availability status |
| `GET/POST /loads` | Session-RPE records; medical write, medical/family read |
| `GET /load-summary?through=yyyy-MM-dd` | Seven day acute load and 28 day weekly chronic average; medical/family |
| `GET /audit` | Medical access audit, restricted to medical staff |

Team assignments on writes are checked against the academy player API, using the caller's propagated bearer token and bounded HTTP timeouts. Coach availability reads check the player's current team, so a stale injury record cannot grant access after a transfer. The service fails closed when the player service cannot verify the scope.

Clinical text is encrypted with AES-256-GCM, random nonces, and academy-bound associated data. Set `MEDICAL_ENCRYPTION_KEY` to a base64-encoded 32-byte key through deployment secrets. The service refuses to start without a valid key. Preserve the key through backup/restore and plan key rotation before replacing it; changing the key without migrating stored ciphertext makes existing records unreadable.

Read/write actions create database audit entries containing actor, player, record, action, and timestamp, without copying clinical text. Outbox events contain IDs/availability only, never diagnoses or treatment. Session-RPE is duration × perceived exertion (0–10); ACWR is descriptive and returns null when the chronic load is zero. It is not an injury diagnosis or a trained prediction model.
