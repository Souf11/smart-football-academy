# Payment domain

MAD invoices, monthly/annual installment plans, settlement, PDF receipts, and automatic overdue reminders are persisted in this service's independent database. Financial reads are restricted to `ADMIN` and the player/family ownership scope; coaches, technical directors, and medical staff have no access.

| API | Behavior |
| --- | --- |
| `GET/POST /api/v1/payments` | Paginated ledger or create an invoice (admin); families must provide their `playerId` filter |
| `GET/PUT/DELETE /api/v1/payments/{id}` | Read, update pending invoice, or cancel pending invoice; changes are admin only |
| `POST /api/v1/payment-plans` | Admin creates up to 24 monthly/annual installments atomically |
| `GET /api/v1/payments/summary?playerId=` | Collected, pending, overdue totals in MAD |
| `POST /api/v1/payments/{id}/settle` | Admin records `CASH` or `BANK_TRANSFER`; requires current `version` and `Idempotency-Key` |
| `GET /api/v1/payments/{id}/receipt` | PDF receipt only for a confirmed payment |
| `POST /api/v1/payments/{id}/checkout` | Admin/family obtains a provider token; requires `Idempotency-Key` |
| `POST /api/v1/payment-webhooks/youcanpay/{academyId}` | Public provider callback authenticated with its raw-body HMAC signature |

Invoice inputs include `playerId`, unique `clientReference`, `planLabel`, decimal `amount`, and ISO `dueDate`; optional verified-by-admin notification contact fields are `recipientEmail` and `recipientSubject`. Updates and cash settlements use optimistic versions. A paid receipt cannot be rewritten or cancelled through this API. Repeating a settlement key with the same values returns the original result; changing its values returns 409.

Before creating an invoice or installment plan, the service verifies the exact player through the authorized player API at `sfa.player-service-url` (`PLAYER_SERVICE_URL`, default `http://localhost:8091`). It propagates the caller's verified bearer token, so the player service applies the same academy scope. Missing or foreign-academy players return 404, denied scope returns 403, and unavailable verification returns 503 without persisting invoices. Verification is bounded by a two-second connection timeout and three-second read timeout, and runs once per plan rather than once per installment. Pending preregistered players remain billable so the first confirmed fee can activate enrollment.

The YouCan Pay adapter follows the provider's [tokenization API](https://docs.youcan.shop/youcan-pay/payment/tokenize). Amounts are converted from MAD to integer minor units on the server; only the public key and token reach the client. Card details are entered through the provider's [yp.js form](https://docs.youcan.shop/youcan-pay/yp-js/getting-started), which the web/mobile team must integrate.

Configure `sfa.payment.youcanpay.private-key`, `public-key`, and `sandbox` through secrets/environment. With no merchant credentials checkout returns 503. Register the public HTTPS callback in the merchant account. The callback checks the provider's [HMAC-SHA256 signature](https://docs.youcan.shop/youcan-pay/webhooks) before selecting any tenant, fetches the transaction through the authenticated [transaction API](https://docs.youcan.shop/youcan-pay/transactions/object), and verifies its ID, order ID, paid status, live environment, MAD currency, and exact amount. Signed callbacks with mismatched amounts are rejected. Delivery IDs are deduplicated transactionally; the resulting `payment.received` event is written to the same outbox transaction as the ledger update.

Live end-to-end acceptance still requires merchant credentials, a registered HTTPS callback, and a provider-approved account. The documented v2 transaction API accepts live keys only. Sandbox tokenization is supported, but sandbox callbacks fail closed instead of treating an unverified sandbox result as a settled payment. Do not enable sandbox mode expecting production settlement.

Pending card checkouts lock invoice edits/cash settlement to prevent a changed amount or duplicate payment while the provider processes the card. A provider failure releases the invoice for a new checkout and publishes `payment.failed`. Administrative reconciliation of abandoned or externally refunded transactions remains a merchant operations workflow; this API does not fabricate cancellations or refunds.

Overdue reminders run per academy and emit at most one `payment.overdue` event per invoice per day. Notification-service delivers those events according to the family's registered preferences. `sfa.payment.reminders-enabled` and `reminder-delay-ms` control this worker; the outbox preserves events when RabbitMQ is unavailable.
