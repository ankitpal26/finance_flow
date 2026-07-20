# Database Notes

Flyway migration `V4__whatsapp_notifications.sql` adds:

- `user_notification_preference` with one row per user, encrypted WhatsApp number storage, opt-in/opt-out timestamps, service-window timestamps and notification selections.
- `notification_delivery` with user-scoped delivery history, provider message SID, status callback timestamps, retry metadata and a unique idempotency key.
- `outbox_event.idempotency_key`, `processing_started_at` and `processing_lease_until` for multi-channel idempotent dispatch with lease recovery.

The schema intentionally does not store full WhatsApp numbers, full message bodies, Twilio credentials, full webhook payloads or complete financial transaction details in notification tables or outbox payloads.

Hibernate remains configured with `ddl-auto=validate`; production schema changes must use Flyway.
