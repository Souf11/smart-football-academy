# Academy domain

The standard deployment hosts player APIs from the `player-service` library alongside the academy organization APIs. PostgreSQL/Flyway owns the schema, with tenant isolation supplied by the common backend library. Empty databases contain no synthetic users or academy data.

`/api/v1/branches`, `/facilities`, `/coaches`, and `/teams` support paginated GET lists, GET by UUID, POST, PUT, and DELETE. Mutations require `ADMIN`; PUT requires the current numeric `version`. A stale or omitted update version returns 409. References must exist in the same academy. A team's coach must belong to its branch; seasons use consecutive years such as `2026-2027`. Referenced branches/coaches cannot be removed until their assignments have been cleared.

Organization lists are restricted to admin/technical director. Coaches can read facilities for scheduling and an assigned team's details; they cannot list unrelated teams or staff contact details. Team mutations publish `team.created`, `team.updated`, and `team.deleted` through the transactional outbox.

See the root backend documentation for identity invitations, staff membership, academy settings, seasons, gateway routes, local startup, and exports. See [player domain APIs](../player-service/README.md) for registrations, player profiles, guardians, consent, documents, progression, and evaluations.
