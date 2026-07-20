# Finance Flow Backend

Secure REST API for the Finance Flow daily expense tracker.

## Technology

- Java 21
- Spring Boot 3.5
- Spring Security with Argon2 password hashing
- Spring Session JDBC
- Spring Data JPA and JDBC reporting projections
- MySQL Server 8.x
- Flyway migrations
- Mailpit for local email testing

## Included modules

| Module | Responsibility |
|---|---|
| `auth` | Registration, email verification, login/logout, password reset, password change and session management |
| `user` | Profile, account export and account-deletion request |
| `financial` | Income settings, 50/30/20 allocation and five-year projections |
| `category` | User-owned expense categories and Need/Want/Saving classification |
| `payment` | User-owned payment method labels |
| `expense` | Expense CRUD, filtering, pagination, bulk entry and CSV export |
| `statementimport` | CSV/XLS/XLSX bank-statement inspection, preview, staging, deduplication and commit |
| `merchantrule` | User-owned merchant classification, category and payment-method rules |
| `reporting` | Dashboard, weekly, monthly, yearly calendar and category aggregates |
| `audit` | User-visible security audit history |
| `notification` | Transactional email outbox and retrying mail processor |
| `security` | Authentication, CSRF, rate limits, secure sessions and application-level tenant isolation |

## Run with a locally installed MySQL Server

1. Install and start MySQL Server 8.x.
2. Bootstrap the local database and development users:

   ```bash
   mysql -u root -p < deploy/mysql/00-bootstrap-local.sql
   ```

3. Confirm the runtime user can connect:

   ```bash
   mysql -u finance_app -p -h 127.0.0.1 finance_flow
   ```

4. Start Mailpit or configure another SMTP server. Mailpit can be started with Docker:

   ```bash
   docker run --rm -p 1025:1025 -p 8025:8025 axllent/mailpit:v1.27
   ```

5. Start Spring Boot:

   Unix:

   ```bash
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
   ```

   Windows:

   ```powershell
   .\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local
   ```

6. Verify health:

   ```bash
   curl http://localhost:8080/actuator/health
   ```

Flyway creates all application tables automatically during startup. Do not create application tables manually.

Inspect tables:

```bash
mysql -u finance_app -p -h 127.0.0.1 -D finance_flow -e "SHOW TABLES;"
```

Expected tables:

```text
SPRING_SESSION
SPRING_SESSION_ATTRIBUTES
annual_financial_plan
app_user
expense
expense_category
flyway_schema_history
imported_transaction
merchant_category_rule
outbox_event
payment_method
security_audit_event
statement_import_batch
statement_import_row
user_financial_setting
user_role
user_token
```

## Docker Compose

```bash
cp .env.example .env
docker compose up --build
```

Services:

- API: `http://localhost:8080`
- Health: `http://localhost:8080/actuator/health`
- Mailpit inbox: `http://localhost:8025`
- MySQL: `localhost:3306`

The `local` profile seeds an Excel-equivalent demo account when `FINANCE_DEMO_ENABLED=true`:

```text
Email:    demo@financeflow.local
Password: ChangeMe123!
```

These credentials and database passwords are development-only. Replace them before any shared or production deployment.

## Reset Procedures

Native local MySQL reset deletes all local Finance Flow data:

```bash
mysql -u root -p < deploy/mysql/99-reset-local.sql
```

Docker reset deletes the Compose MySQL volume:

```bash
docker compose down -v
docker compose up --build
```

## Database Identities

The local and Docker bootstraps create two application identities:

- `finance_owner`: Flyway migration owner with schema DDL privileges on `finance_flow.*`.
- `finance_app`: Spring Boot runtime user with only `SELECT`, `INSERT`, `UPDATE` and `DELETE` on `finance_flow.*`.

Never use the MySQL `root` account or `finance_owner` as the Spring Boot runtime identity.

## Tenant Isolation

MySQL does not provide the earlier database row-level security layer. Tenant isolation is enforced through:

- Authenticated user IDs from the Spring Security principal only.
- Repository and service predicates that include `userId` for user-owned data.
- `404` responses for resources not owned by the authenticated user.
- `@EnableMethodSecurity` and authenticated controller method guards.
- Service validation that prevents assigning another user's category or payment method.
- Composite tenant foreign keys from `expense(user_id, category_id)` and `expense(user_id, payment_method_id)`.
- Cross-user integration tests for expenses, settings, sessions and audit history.
- Cross-user integration tests for imports, import rows, commit, category assignment, payment-method assignment and merchant rules.

## Bank Statement Import

Supported formats are CSV, XLS and XLSX. PDF statements, Account Aggregator integration, Google Pay/PhonePe/Paytm direct integrations, SMS reading, notification reading, bank passwords, UPI PINs and OTPs are intentionally unsupported.

Default limits:

```text
max-file-size-bytes: 10485760
max-rows: 10000
max-columns: 100
preview-sample-rows: 10
abandoned-preview-retention-days: 30
```

Import flow:

1. `POST /api/v1/imports/bank-statements/inspect` with multipart `file`.
2. Confirm or correct the detected mapping.
3. `POST /api/v1/imports/bank-statements/preview` with multipart `file` and JSON `mapping`.
4. Review rows with `GET /api/v1/imports/{importId}/rows`.
5. Patch rows or use bulk update.
6. `POST /api/v1/imports/{importId}/commit`.

Preview stores normalized staging rows only and creates no expenses. Commit first creates canonical `imported_transaction` rows with `UNIQUE(user_id, deduplication_hash)` as the final duplicate boundary. Expenses are created only for selected debit rows classified as `EXPENSE` with owned confirmed category and payment method. Imported expenses use `source=BANK_STATEMENT`, link to `expense.source_transaction_id`, and automatically appear in the existing expense, dashboard and reporting APIs.

Deduplication uses SHA-256. Strong fingerprints include algorithm version, user id, normalized account label, direction, amount, transaction date and normalized reference number. Fallback fingerprints include timestamp/date, direction, amount, normalized narration and balance when available.

Classification is heuristic and reviewable. Debit is only a candidate expense. Credits, transfers, refunds, investments, loan payments, credit-card payments and cash withdrawals are excluded by default unless the user changes row review data.

Merchant rules are user-owned, do not support regular expressions, and can suggest classification, category, payment method and payment channel. Active duplicate rules are blocked by a generated MySQL uniqueness key. Rule `times_used` is incremented only when the rule contributes to a committed row.

Security and privacy:

- Import endpoints use the existing session authentication and CSRF header.
- User id is derived only from the authenticated principal.
- Uploaded file bytes are never stored in MySQL.
- Inspect sample rows redact obvious complete numeric account/reference values.
- Statement contents are not logged.
- Category and payment-method confirmations are checked against the authenticated user.
- Abandoned `PREVIEW_READY`, `FAILED` and `CANCELLED` previews are cleaned up; committed canonical transactions and expenses are never auto-deleted.

Sample curl sequence:

```bash
curl -c cookies.txt http://localhost:8080/api/v1/auth/csrf
# Send the XSRF-TOKEN cookie value as X-XSRF-TOKEN for unsafe requests.

curl -b cookies.txt -c cookies.txt \
  -H "X-XSRF-TOKEN: <csrf-cookie-value>" \
  -F "file=@statement.csv;type=text/csv" \
  http://localhost:8080/api/v1/imports/bank-statements/inspect

curl -b cookies.txt -c cookies.txt \
  -H "X-XSRF-TOKEN: <csrf-cookie-value>" \
  -F "file=@statement.csv;type=text/csv" \
  -F "mapping=@mapping.json;type=application/json" \
  http://localhost:8080/api/v1/imports/bank-statements/preview

curl -b cookies.txt -c cookies.txt \
  -H "Content-Type: application/json" \
  -H "X-XSRF-TOKEN: <csrf-cookie-value>" \
  -d '{"createMerchantRules":true}' \
  http://localhost:8080/api/v1/imports/<importId>/commit
```

## Authentication Model

The application uses a server-side session cookie. The React application first calls `GET /api/v1/auth/csrf`, then sends the `X-XSRF-TOKEN` header on state-changing requests. The session cookie is HttpOnly. In production set:

```text
SESSION_COOKIE_SECURE=true
SESSION_COOKIE_NAME=__Host-finance_session
FINANCE_ALLOWED_ORIGINS=https://your-domain.example
FINANCE_FRONTEND_URL=https://your-domain.example
```

Use one HTTPS origin for the React application and API whenever possible.

## Migrations

- `src/main/resources/db/migration/mysql/V1__core_schema.sql`: identity, finance, expense, outbox, audit and Spring Session tables.
- `src/main/resources/db/migration/mysql/V2__indexes.sql`: reporting, lookup, cleanup and session-supporting indexes.
- `src/main/resources/db/migration/mysql/V3__statement_import.sql`: bank-statement staging, canonical imported transactions, merchant rules and imported-expense linkage.
- `src/main/resources/db/migration/mysql/V4__whatsapp_notifications.sql`: WhatsApp notification preferences, delivery history, and outbox idempotency/lease columns.

Production schema changes must be made through a new Flyway migration. Hibernate is configured with `ddl-auto=validate`.

## Tests

```bash
./mvnw clean test
./mvnw clean verify
```

On Windows:

```powershell
.\mvnw.cmd clean test
.\mvnw.cmd clean verify
```

The MySQL integration tests use Testcontainers and require Docker. They run with strict SQL behavior including `ONLY_FULL_GROUP_BY`.

The budget regression verifies the workbook baseline:

- Monthly income: 45800.00
- Needs budget: 22900.00
- Wants budget: 13740.00
- Savings target: 9160.00
- Weekly limit: 2000.00
- June 2026 expense total: 1038.00
- Remaining income: 44762.00
- Weekly ratio: 52 percent

## API Documentation

See [`docs/API.md`](docs/API.md) and [`docs/api.http`](docs/api.http).

## WhatsApp Notifications

WhatsApp notifications use the official Twilio WhatsApp integration only. They default to disabled and the backend starts without Twilio credentials when `WHATSAPP_ENABLED=false`.

When enabled, configure Twilio, a public HTTPS base URL, and independent base64 keys for phone encryption and lookup HMACs. Full phone numbers are encrypted with AES-256-GCM and are never returned by APIs; responses use masked values only.

Local Sandbox flow:

1. Create or open the Twilio WhatsApp Sandbox.
2. Copy the Sandbox number and join code.
3. Send the join message from the test WhatsApp number.
4. Expose this backend through an HTTPS tunnel, for example `ngrok http 8080`.
5. Configure Twilio webhooks:
   - `https://public-host/api/v1/webhooks/twilio/whatsapp/inbound`
   - `https://public-host/api/v1/webhooks/twilio/whatsapp/status`
6. Set `FINANCE_PUBLIC_BASE_URL=https://public-host`.
7. Opt in through Finance Flow, send a test message, inspect delivery history, then send `STOP` from WhatsApp to verify opt-out.

Production scheduled notifications require an approved WhatsApp sender. Outside the 24-hour customer-service window opened by inbound user messages, configure approved Twilio Content Template SIDs. Missing Content SIDs fail the delivery permanently instead of silently falling back to free-form text.

See [`docs/WHATSAPP_NOTIFICATIONS.md`](docs/WHATSAPP_NOTIFICATIONS.md) for the full setup, API, webhook, retry, and security details.
