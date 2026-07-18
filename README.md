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
outbox_event
payment_method
security_audit_event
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
