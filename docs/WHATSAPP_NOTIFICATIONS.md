# WhatsApp Notifications

Finance Flow supports WhatsApp notifications through the official Twilio WhatsApp integration. Unofficial WhatsApp Web automation, browser automation, groups, media messages and inbound expense creation are not implemented.

## Configuration

WhatsApp is disabled by default:

```text
WHATSAPP_ENABLED=false
```

Required when enabled:

```text
WHATSAPP_ENABLED=true
WHATSAPP_PROVIDER=TWILIO
TWILIO_ACCOUNT_SID=AC...
TWILIO_AUTH_TOKEN=...
TWILIO_WHATSAPP_FROM=whatsapp:+14155238886
TWILIO_WHATSAPP_SANDBOX=true
TWILIO_WHATSAPP_ALLOW_FREEFORM=true
TWILIO_WHATSAPP_SANDBOX_JOIN_CODE=join example-code
FINANCE_PUBLIC_BASE_URL=https://public-domain-or-https-tunnel
FINANCE_PHONE_ENCRYPTION_KEY=<base64-encoded-32-byte-key>
FINANCE_PHONE_LOOKUP_HMAC_KEY=<base64-encoded-random-key>
```

Content Template SIDs are optional for local free-form Sandbox testing inside an open customer-service window, but production scheduled notifications normally require them:

```text
TWILIO_CONTENT_SID_TEST=
TWILIO_CONTENT_SID_DAILY_SUMMARY=
TWILIO_CONTENT_SID_WEEKLY_SUMMARY=
TWILIO_CONTENT_SID_BUDGET_ALERT=
TWILIO_CONTENT_SID_IMPORT_REVIEW=
TWILIO_CONTENT_SID_SECURITY_ALERT=
```

No health endpoint sends a Twilio message or validates credentials by making a Twilio network call.

## Sandbox Flow

1. Create or open the Twilio WhatsApp Sandbox.
2. Copy the Sandbox number and join code.
3. Send the join message from the test WhatsApp number.
4. Expose the local backend through HTTPS:

```bash
ngrok http 8080
```

5. Configure Twilio webhooks:

```text
https://public-host/api/v1/webhooks/twilio/whatsapp/inbound
https://public-host/api/v1/webhooks/twilio/whatsapp/status
```

6. Set `FINANCE_PUBLIC_BASE_URL=https://public-host`.
7. Opt in through Finance Flow.
8. Send a test message.
9. Observe `/api/v1/notification-deliveries`.
10. Send `STOP` from WhatsApp and verify opt-out.

Do not expose MySQL, DBeaver, private Actuator endpoints or local admin tools through the tunnel.

## Service Window And Templates

Inbound WhatsApp messages open a 24-hour customer-service window. Send-mode resolution is centralized:

```text
Configured Content SID -> CONTENT_TEMPLATE
No Content SID + open service window + free-form enabled -> FREEFORM
Otherwise -> FAILED with WHATSAPP_TEMPLATE_REQUIRED or WHATSAPP_SANDBOX_NOT_JOINED
```

Scheduled daily, weekly, budget, import and security notifications use the same logic. A Twilio accepted or queued response only means Twilio accepted the request; final delivery state is updated by status callbacks.

## Storage And Consent

Users must explicitly opt in. Phone numbers are normalized to strict E.164, encrypted with AES-256-GCM using a random nonce, and stored with only ciphertext, last four digits and an HMAC-SHA256 lookup hash. The encryption key and HMAC key are independent.

Opt-out disables WhatsApp, sets `OPTED_OUT`, cancels pending unsent WhatsApp deliveries, preserves history and keeps email notifications unchanged. Inbound `STOP`, `UNSUBSCRIBE`, `CANCEL`, `END` and `QUIT` are recognized case-insensitively.

## Outbox And Retry

WhatsApp notifications are created as safe transactional outbox payloads containing IDs and routing fields, not phone numbers or message bodies. The existing `OutboxProcessor` claims rows with a processing lease, dispatches outside the database transaction, and stores the Twilio message SID on `notification_delivery`.

Stable idempotency keys prevent duplicate scheduler and API sends:

```text
TEST_WHATSAPP:{userId}:{clientRequestId}
DAILY_EXPENSE_SUMMARY:{userId}:{localDate}
WEEKLY_EXPENSE_SUMMARY:{userId}:{weekStart}
BUDGET_THRESHOLD_ALERT:{userId}:{yearMonth}:{budgetBucket}:{threshold}
IMPORT_REVIEW_READY:{userId}:{importId}
SECURITY_LOGIN_ALERT:{userId}:{securityAuditEventId}
PASSWORD_CHANGED_ALERT:{userId}:{securityAuditEventId}
```

Transient provider failures are retried with backoff and jitter. Permanent failures such as missing templates, invalid configuration, invalid recipients or authentication failures are not retried indefinitely.

## Security

Normal notification APIs require session-cookie authentication and CSRF. Twilio webhooks are exact unauthenticated POST form endpoints, excluded from CSRF only for:

```text
/api/v1/webhooks/twilio/whatsapp/status
/api/v1/webhooks/twilio/whatsapp/inbound
```

Every webhook validates `X-Twilio-Signature` using the Twilio SDK against `FINANCE_PUBLIC_BASE_URL` plus the request path. Source IP alone is not trusted.
