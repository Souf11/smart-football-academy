# Training and matches API

This service owns sessions, reusable exercises, session drills, attendance, fixtures,
convocations, lineups, formations and individual match performances. It uses the shared
JWT, academy isolation, error format and transactional outbox. Dates are UTC ISO instants;
the client chooses the display timezone.

All routes start with `/api/v1`. Lists of sessions and matches require `teamId`, `from`
and `until`; `page` defaults to 0 and `size` to 20 (maximum 100). Their time windows are
half open and return any event overlapping the interval. UUID references are validated
against the academy service before a team schedule or player attendance/roster is written.
The configured `sfa.player-service-url` must point at the academy deployment containing
the player APIs. REST reads propagate the caller's JWT and use 2s connect/3s read timeouts.
An unavailable directory returns HTTP 503 and writes no partial attendance data.

| Route | Behavior |
| --- | --- |
| `GET/POST /trainings` | List/create sessions |
| `GET /trainings/summary?teamId=UUID` | Scoped staff dashboard counts and recorded attendance rate |
| `GET /trainings/{id}` | Session detail |
| `PUT /trainings/{id}?version=0` | Edit/reschedule a scheduled session, checking its last version |
| `POST /trainings/{id}/status/{COMPLETED\|CANCELLED}` | Finalize/cancel a scheduled session |
| `GET/POST /trainings/{id}/drills` | Ordered session exercises, including optional tactical diagram text |
| `DELETE /trainings/{id}/drills/{drillId}` | Remove an exercise from a scheduled session |
| `GET /trainings/{id}/attendance` | Staff attendance roster |
| `GET /trainings/{id}/attendance/export?format=pdf\|xlsx` | Scoped staff export of at most 5,000 marked rows; no notes |
| `GET/PUT /trainings/{id}/attendance/{playerId}` | Read own/child attendance; coach/director records attendance |
| `GET/POST /exercises` | Reusable academy exercise library |
| `GET/POST /matches` | List/create fixtures |
| `GET /matches/{id}` | Fixture, formation, score and academy team's outcome |
| `PUT /matches/{id}?version=0` | Edit/reschedule a scheduled fixture with optimistic conflict checks |
| `GET/PUT /matches/{id}/convocations` | Staff draft roster; at most 50 distinct players |
| `POST /matches/{id}/convocations/publish` | Publish a nonempty roster exactly once |
| `GET /matches/{id}/convocations/{playerId}` | Read own/child convocation |
| `PUT /matches/{id}/convocations/{playerId}/response` | Confirm or decline own/child convocation |
| `GET/PUT /matches/{id}/lineup` | At most 11 players; unique player and jersey, one captain/goalkeeper maximum |
| `PUT /matches/{id}/formation` | Formation such as `4-3-3` |
| `GET/PUT /matches/{id}/performances` | Buteurs and minutes played; roster/duration/score consistency checked |
| `PUT /matches/{id}/result` | Final score; scheduled to completed |
| `POST /matches/{id}/cancel` | Cancel a scheduled fixture |

Mutations require `TECHNICAL_DIRECTOR`, or `COACH` with the team's UUID in signed
`team_ids`. Academy administrators have read access. Team members can read schedules
and lineups; full attendance/convocation rosters remain staff-only. Individual attendance
and convocation routes also require the signed player/guardian relationship claims.

The summary counts scheduled, completed and cancelled sessions for the requested team.
Attendance figures exclude cancelled sessions and players whose attendance has not been
marked. `attendanceRatePct` is `(PRESENT + LATE) / (PRESENT + ABSENT + LATE + INJURED) * 100`,
rounded to two decimal places; it is `null` when no marks exist. The dashboard and export
require staff read permissions and the same team/academy scope as the underlying session.
Exports include session/title/time, team/player UUIDs, status and recording time; neither
free-text notes nor staff account identifiers are exported. Files use real XLSX cells or
embedded-font PDF output and carry `Cache-Control: no-store`.

Offline attendance replay uses the same PUT route:

```json
{
  "operationId": "874164d3-e307-4ecf-ae23-9ce8903342fd",
  "expectedVersion": 0,
  "status": "LATE",
  "note": "Arrived ten minutes after warmup"
}
```

`status` is `PRESENT`, `ABSENT`, `LATE` or `INJURED`. New records start at version 0;
updates send the last returned version. A repeated operation returns its original result.
Reusing an operation ID with different content or submitting a stale version returns 409.
The client retains its offline queue until successful acknowledgement and asks the coach
to resolve a 409; it must not silently overwrite the current record. Finalized sessions
reject new attendance edits, while already accepted replay operations still succeed.

Outbox events: `attendance.recorded`, `session.completed`, `match.convocations.published`
and `match.finished`. Each includes the team and aggregate/player UUIDs, without medical
notes. Their shared envelope includes academy, version, event UUID and timestamp.

Tests use H2 in PostgreSQL mode and validate the Flyway schema. They verify tenant ID
isolation, roles/team scope, offline replay/conflicts and fixture state transitions. Run
`mvn -pl services/training-match-service -am test` from `backend/` with Java 21.

PostgreSQL/RabbitMQ integration, network failure/load testing and mobile offline storage
are separate runtime/client acceptance checks. The overlap check rejects existing local
team schedule conflicts; it does not provide a distributed facility booking system.
