# Security Notes

The backend keeps session-cookie authentication, method security and cookie CSRF protection enabled for normal APIs.

WhatsApp-specific controls:

- Explicit opt-in is required before storing a WhatsApp number.
- Full numbers are normalized, encrypted with AES-256-GCM and never returned by APIs.
- A separate HMAC-SHA256 lookup hash is used for inbound phone matching.
- Webhooks validate `X-Twilio-Signature`; only exact Twilio webhook paths are public and excluded from CSRF.
- Webhook request bodies are limited and must be form encoded.
- STOP-style inbound messages opt the user out and cancel pending unsent WhatsApp work.
- Delivery history is always filtered by the authenticated user.
- Twilio credentials, encryption keys, full phone numbers, message bodies and complete webhook payloads must not be logged or committed.
