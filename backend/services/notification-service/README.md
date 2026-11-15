# Notifications API and delivery

This service persists team announcements, parent/staff messages, each recipient's inbox,
contact preferences and delivery attempts. Shared tenant isolation applies to every record.

| Route | Behavior |
| --- | --- |
| `GET /api/v1/notifications` | Current subject's delivered inbox; `page`, `size` (maximum 100) |
| `GET /api/v1/notifications/unread` | Current subject's unread count |
| `PUT /api/v1/notifications/{id}/read` | Mark only an owned inbox entry as read |
| `GET/PUT /api/v1/notifications/preferences` | Read/register contact and channel preferences |
| `GET /api/v1/notifications/contacts?teamId=UUID` | Same-team parent/staff subject directory; no email or phone disclosure |
| `POST /api/v1/notifications/messages` | Staff ↔ parent message within a shared team |
| `GET /api/v1/announcements?teamId=UUID` | Team announcements only, excluding private reminders/messages |
| `POST /api/v1/announcements` | Admin/director/assigned coach creates a team announcement |
| `GET /api/v1/announcements/{id}` | Author/admin delivery status; recipients see content without other recipients' details |
| `POST /api/v1/announcements/{id}/retry` | Author/admin requeues failed/unsupported deliveries after provider recovery |

Preferences registration takes booleans `inApp`, `email`, `push`, `sms`, `whatsapp`
and optional `pushToken`. Subject, staff role, team/player relationships, email and phone
are derived from verified JWT claims; the request cannot nominate someone else's identity
or email address. Email requires `email_verified`; phone requires `phone_number_verified`.
Call registration after login/refresh so signed membership changes reach the directory.

An announcement request contains `operationId` (UUID), `teamId` (UUID), `title`, `body`
and `channels`, such as `["IN_APP", "EMAIL", "PUSH"]`. A direct message contains
`operationId`, `recipientSubject`, `title`, `body`. Retrying the same operation does not
duplicate deliveries. Reusing it for different content returns 409. Team announcement
delivery targets contacts registered for that team at send time.

IN_APP delivery is durable immediately. Disabled channels become `SKIPPED` and do not
appear in the inbox. Missing destinations/providers become `UNSUPPORTED`. Delivery
statuses never imply an SMS/push/email was sent when no provider accepted it. Async
email/webhook attempts use database locks, persistent state and exponential backoff;
after five failed attempts the status becomes `FAILED`. SMTP is at-least-once: a worker
crash after SMTP accepts a message and before commit can produce a duplicate.
Changing preferences also suppresses queued channels that have been disabled.

SMTP settings use the shared `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`
environment variables. Set `sfa.notifications.mail.from` for the sender address. The
delivery poll interval is `sfa.notifications.delivery.poll-ms` (default 5000).

Optional push/SMS/WhatsApp bridges configure:

```yaml
sfa:
  notifications:
    providers:
      push:
        url: https://your-provider-bridge.example/send
        token: ${PUSH_BRIDGE_TOKEN}
```

Replace `push` with `sms` or `whatsapp` for those channels. The bridge contract is an
HTTPS POST containing `deliveryId`, `channel`, `destination`, `title`, `body`, with an
`Idempotency-Key` header and optional bearer token. Return 2xx only after accepting the
delivery. Redirects are disabled; connection/read timeouts are 5s/10s. The bridge is the
deployment-specific adapter to FCM/APNs or a chosen messaging provider. There is no
built-in paid provider account or browser WebSocket transport.

RabbitMQ queue `sfa.notification.domain` binds to shared exchange `sfa.domain.events` for
`attendance.recorded` (ABSENT/LATE only, family contacts), `session.completed`,
`match.finished`, `match.convocations.published`, `payment.received`, `payment.overdue`
and `report.published`. Families are never sent unreviewed `report.generated` reports.
Event UUIDs deduplicate reminders within an academy. Payment events can include
`recipientEmail`/`recipientSubject` when a parent has not registered a contact yet.
Invalid event envelopes go to `sfa.notification.failed` through a dead-letter exchange;
transient listener failures use the shared Rabbit retry configuration.

Set `sfa.notifications.delivery.enabled=false` and
`sfa.notifications.events.enabled=false` to disable background consumers in isolated
tests. H2/Flyway integration tests cover tenant isolation, ownership, preferences,
idempotency and parent/staff scope; worker tests cover success, retry and unsupported
providers. Run `mvn -pl services/notification-service -am test` from `backend/`.
