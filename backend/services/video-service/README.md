# Video API

This service owns private video objects, resumable upload sessions, analysis jobs and their dispatch outbox. PostgreSQL migrations run at startup. The MinIO bucket must already exist, have no anonymous access policy and allow the application's credentials to read/write/delete. Set `MINIO_ENDPOINT` for the internal storage network and `MINIO_PUBLIC_ENDPOINT` for client-accessible signed URLs; signing uses the configured S3 region (`sfa.storage.region`, default `us-east-1`) without contacting the public endpoint. Set `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`, `MINIO_BUCKET`, database and Keycloak settings from the backend runbook.

All API calls need a verified JWT with `academy_id`. Coaches need the relevant `team_ids` claim. Only a technical director, assigned coach or the legacy analyst role can upload and request analysis; academy administrators have read access. All access stays inside the token's academy. Video capture and AI analysis consent for every player in the team is checked against the player API; an unavailable consent service blocks the operation.

## Resumable transport

1. `POST /api/v1/videos/multipart-uploads` with JSON:

   ```json
   {"metadata":{"teamId":"11111111-1111-1111-1111-111111111111","matchId":null,"title":"U15 training","category":"U15"},"contentType":"video/mp4","sizeBytes":33554432}
   ```

2. Store the returned `videoId`, `uploadId` and `partSizeBytes` on the client. A session lasts seven days. Slice the video into the advertised 16 MiB parts, with only the final part allowed to be smaller. `GET /api/v1/videos/{videoId}/upload-session` restores the session after an application restart.
3. `GET /api/v1/videos/{videoId}/parts/{partNumber}` returns a PUT URL valid for 15 minutes. PUT that part directly to MinIO and retain the ETag from its response. Re-uploading the same part number replaces that part, making network interruption recoverable without resending earlier parts. Configure MinIO CORS to expose `ETag` to the approved client origins.
4. `POST /api/v1/videos/{videoId}/complete-multipart` with `{"parts":[{"partNumber":1,"etag":"0123456789abcdef0123456789abcdef"},{"partNumber":2,"etag":"fedcba9876543210fedcba9876543210"}]}`. Strip surrounding ETag quotes before sending. The API sorts parts, requires a contiguous complete set, completes the object, checks its actual size, MIME metadata and container signature, then automatically persists a queued analysis job in the same transaction.
5. `DELETE /api/v1/videos/{videoId}/upload-session` aborts an unfinished multipart upload. Expired sessions are also aborted by retention processing.

`POST /api/v1/videos` accepts a streamed multipart `file` and JSON `metadata` part for small/simple uploads. `POST /api/v1/videos/uploads` offers a single presigned PUT, followed by `POST /{id}/complete`; this convenience flow is retryable but does not resume individual parts. The multipart flow above provides actual resumption.

## Pitch calibration

Distances and speeds need the position of the pitch in the picture. `metadata` accepts an optional `calibration` in every upload flow, and `PUT /api/v1/videos/{id}/calibration` sets or replaces it on a stored video:

```json
{"atSeconds":0,"area":"FULL","lengthM":105,"widthM":68,"points":[{"x":0.12,"y":0.07},{"x":0.89,"y":0.05},{"x":0.89,"y":0.94},{"x":0.13,"y":0.94}]}
```

`points` are the corners of the area as seen in the frame at `atSeconds`: top-left, top-right, bottom-right, bottom-left, as fractions of the frame width and height. `area` is `FULL`, `LEFT_HALF`, `RIGHT_HALF`, `LEFT_BOX` or `RIGHT_BOX`; `lengthM` and `widthM` always describe the whole pitch. The corners must form a convex shape. A new calibration applies to the next analysis, so request one with `POST /{id}/analysis`.

## Reading and jobs

`GET /api/v1/videos?teamId=...&page=0&size=20` lists ready assets. `GET /{id}` retrieves metadata. `GET /{id}/playback` issues an audited five-minute URL after rechecking consent. The object is served inline. Download URLs are disabled unless `sfa.storage.download-enabled=true`; a signed stream can still be captured by an authorized viewer, so this flag is a client policy, not DRM. Full raw videos are staff-only; approved individual statistics are available through analytics.

`GET /{id}/jobs` and `GET /jobs/{jobId}` expose `QUEUED`, `DISPATCHED`, `SUCCEEDED`, or `FAILED`. Upload completion automatically starts the first analysis. `POST /{id}/analysis` requests reanalysis only when no queued/dispatched job already exists. `DISPATCHED` means the broker accepted the job; it does not claim that the AI has completed it. Missing workers leave jobs visible in this state. A failed job carries the worker's reason in `error`.

The persisted job itself is a transactional outbox entry. Dispatch uses persistent messages, publisher confirms, mandatory routing and bounded retry backoff. A crash after publication can redeliver the same `jobId`; workers must deduplicate this ID. Tenant context is restored before database work in broker consumers and scheduled tasks. Read `../analytics-service/README.md` for the shared JSON contract.

Video access and upload events use the common transactional domain outbox. Retention removes objects after 365 days by default (`sfa.storage.retention-days`) and retains tombstone metadata/audit history. The durable `sfa.video.academy-settings` queue consumes version-1 `academy.settings.updated` domain events whose payload includes `rawVideoRetentionDays`. Policy is persisted per academy; duplicate events and events older than the last accepted `occurredAt` are ignored. Changes affect existing stored videos as well as new uploads. Playback checks current policy immediately, while scheduled object deletion uses the same policy and runs hourly. Production should configure bucket lifecycle rules to abort incomplete multipart uploads as an additional safeguard. Object-store and SQL commits cannot be atomic: an orphan created immediately before a database failure requires lifecycle cleanup. Antivirus scanning, FFmpeg normalization, GPU inference and generation of isolated player clips belong to the separate media/AI worker and are not simulated by this service.
