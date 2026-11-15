# Analytics API and worker contract

Analytics stores measured worker results and the model version that produced them. It does not generate invented statistics or run the separate Python/GPU pipeline. Each entity is scoped to the verified academy through the common tenant persistence configuration.

## API

- `GET /api/v1/analytics/reports?teamId=...&page=0&size=20`: staff reports for an authorized team, including reports pending identification/review.
- `GET /api/v1/analytics/players/{playerId}/reports`: reviewed reports for an authorized player/family member. Current parental video/AI consent is rechecked with the player API for family access.
- `GET /api/v1/analytics/reports/{id}`: a staff-scoped report, or a reviewed report belonging to the requesting player/parent.
- `GET /api/v1/analytics/reports/{id}/export?format=pdf|xlsx`: exports the same authorized report as a real PDF or Excel workbook, including source identifiers, model version, review state, measured KPIs, confidence and worker summary. The report's existing team, family, review and revocable-consent gates apply unchanged. Responses are attachments with `Cache-Control: no-store`.
- `PUT /api/v1/analytics/reports/{id}/identification`: assigned coach/technical director verifies or corrects a tracking identity with `{"playerId":"...","jerseyNumber":7,"playerName":"Player 7","expectedVersion":0}`. Player membership is verified against the player API. This invalidates any earlier review.
- `POST /api/v1/analytics/reports/{id}/review`: `{"expectedVersion":1}` publishes a report only after identification was validated. Concurrent modifications return 409. A `report.published` event carries `reportId`, `playerId`, `teamId` and reviewing subject for notification processing.
- `GET /api/v1/analytics/dashboard?teamId=...`: report and coach-review counts for the team.
- `GET /api/v1/analytics/players/{playerId}/progression`: paginated measured samples across reviewed analyses, with completion time, model version and confidence. It uses the same player/family authorization and revocable consent checks as reports.
- `GET /api/v1/analytics/teams/{teamId}/similarity?playerId=...&limit=10`: staff-only comparison within an authorized team, taking the latest reviewed sample per player from at most 500 reviewed reports. It returns normalized Euclidean feature distance over distance, speed, sprints, passes and shots. This is a deterministic comparison of measured samples, not a predicted potential or medical diagnosis. Results are limited to 20.
- `GET /api/v1/analytics/thresholds/U15` and `PUT /api/v1/analytics/thresholds/U15`: per-academy/category sprint and high-intensity speed settings. Admin/technical director writes use `{"sprintKmh":22,"highIntensityKmh":16,"expectedVersion":null}` when creating, then the returned version on updates. High-intensity speed cannot exceed sprint speed. No unconfigured category is silently assigned invented defaults. Updates publish `analytics.thresholds.updated` through the domain outbox; AI workers must consume this event and apply the category/version when calculating future results. Historical measured results are preserved.
- `GET /api/v1/analytics/football/fixtures?league=200&season=2026`: configured API-Football integration. The endpoint is fixed, preventing user-controlled external destinations. API credentials never appear in the response.

Existing web/mobile services are mocks. Integrating these APIs into those clients requires separate frontend work.

## Rabbit contract, version 1

Use the durable topic exchange `sfa.analysis.events`. Messages have content type `application/json`, persistent delivery and a unique `eventId`. Broker credentials/ACLs must allow only video-service to publish `analysis.requested` and only trusted AI workers to publish completion/failure events. An academy ID received from an untrusted broker publisher is not an authorization boundary.

Video-service publishes routing key `analysis.requested`:

```json
{
  "schemaVersion": 1,
  "eventId": "11111111-1111-1111-1111-111111111111",
  "type": "analysis.requested",
  "academyId": "22222222-2222-2222-2222-222222222222",
  "jobId": "11111111-1111-1111-1111-111111111111",
  "videoId": "33333333-3333-3333-3333-333333333333",
  "teamId": "44444444-4444-4444-4444-444444444444",
  "matchId": "55555555-5555-5555-5555-555555555555",
  "title": "U15 match",
  "category": "U15",
  "objectKey": "22222222-2222-2222-2222-222222222222/44444444-4444-4444-4444-444444444444/33333333-3333-3333-3333-333333333333",
  "createdAt": "2026-11-15T10:00:00Z"
}
```

The GPU worker consumes `sfa.analysis.requests`, reads the object from its configured private bucket, normalizes it and runs inference. It must deduplicate `jobId`. The analytics queue independently records the authoritative request so that arbitrary job/video/team combinations cannot be ingested.

After success the worker publishes routing key `analysis.completed`:

```json
{
  "schemaVersion": 1,
  "eventId": "66666666-6666-6666-6666-666666666666",
  "type": "analysis.completed",
  "academyId": "22222222-2222-2222-2222-222222222222",
  "jobId": "11111111-1111-1111-1111-111111111111",
  "videoId": "33333333-3333-3333-3333-333333333333",
  "teamId": "44444444-4444-4444-4444-444444444444",
  "completedAt": "2026-11-15T10:15:00Z",
  "modelVersion": "academy-pipeline:validated-model-version",
  "players": [{
    "trackingId": "track-7",
    "playerId": "77777777-7777-7777-7777-777777777777",
    "jerseyNumber": 7,
    "playerName": "Player 7",
    "distanceKm": 4.5,
    "sprints": 12,
    "topSpeedKmh": 23.1,
    "passes": 33,
    "shots": 2,
    "teamPossessionPct": 51.0,
    "confidence": 0.91,
    "heatZones": [{"x": 50, "y": 30, "intensity": 0.7}],
    "aiSummary": "A worker-generated summary based on measured results."
  }]
}
```

Examples illustrate the schema; they are not seeded performance data. Coordinates use 0–100 pitch percentages, intensity/confidence use 0–1. Negative/impossible metrics and duplicate players/tracking IDs are rejected. A result must match a previously observed job/video/team/academy and have a plausible completion timestamp. Replayed `eventId` or `jobId` does not duplicate or overwrite reports. Use pseudonyms for AI/LLM requests, avoiding medical data.

For failure publish the same correlation fields with `type: "analysis.failed"` to that routing key. Video-service updates its job; analytics creates no success report. Independent durable queues are `sfa.analytics.analysis.events` and `sfa.video.analysis.results`. Both services declare topology before use; video-service also declares the analytics request projection queue so that jobs are not missed when analytics starts later. Invalid messages go to the corresponding `.dead` queue after configured retry handling. Repair/replay an out-of-order result after its request projection is present; never invent an analysis request to make a message pass validation.

## External football data

Set `FOOTBALL_API_KEY` and `FOOTBALL_DAILY_LIMIT`. Redis caches fixtures for six hours and enforces the per-academy daily request budget across replicas. Connections time out after two seconds, reads after five seconds; three consecutive failures open a 30-second circuit. Missing credentials return 503, quota exhaustion returns 429, provider/cache failures return 503. The API key is sent only as `x-apisports-key` to the fixed provider endpoint. The adapter follows the [official API-Football documentation](https://www.api-football.com/documentation-v3). Live provider behavior needs verification with real credentials; no provider call is made by the integration tests.
