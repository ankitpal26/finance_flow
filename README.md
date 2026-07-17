# Finance Flow Backend

Secure REST API for the Finance Flow daily expense tracker.

## Technology

- Java 21
- Spring Boot 3.5
- Spring Security with Argon2 password hashing
- Spring Session JDBC
- Spring Data JPA and JDBC reporting projections
- PostgreSQL 17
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
| `security` | Authentication, CSRF, rate limits, tenant context and PostgreSQL RLS integration |

## Local development

### Fastest route: Docker Compose

```bash
cp .env.example .env
docker compose up --build
```

Services:

- API: `http://localhost:8080`
- Health: `http://localhost:8080/actuator/health`
- Mailpit inbox: `http://localhost:8025`
- PostgreSQL: `localhost:5432`

The `local` profile seeds an Excel-equivalent demo account when `FINANCE_DEMO_ENABLED=true`:

```text
Email:    demo@financeflow.local
Password: ChangeMe123!
```

These credentials and database passwords are development-only. Replace them before any shared or production deployment.

### Run Java directly

Requirements: Java 21, Maven 3.6.3 or later and PostgreSQL.

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

## Database identities

The sample PostgreSQL bootstrap creates two roles:

- `finance_owner`: owns schema objects and runs Flyway.
- `finance_app`: runtime role with DML access only; it does not own tables and does not bypass row-level security.

Never use the owner identity as the runtime application identity.

## Authentication model

The application uses a server-side session cookie. The React application first calls `GET /api/v1/auth/csrf`, then sends the `X-XSRF-TOKEN` header on state-changing requests. The session cookie is HttpOnly. In production set:

```text
SESSION_COOKIE_SECURE=true
SESSION_COOKIE_NAME=__Host-finance_session
FINANCE_ALLOWED_ORIGINS=https://your-domain.example
FINANCE_FRONTEND_URL=https://your-domain.example
```

Use one HTTPS origin for the React application and API whenever possible.

## Migrations

- `V1__core_schema.sql`: identity, finance, expense, outbox, audit and session tables.
- `V2__row_level_security.sql`: tenant policies and least-privilege grants.
- `V3__reporting_indexes.sql`: reporting and lookup indexes.

Production schema changes must be made through a new Flyway migration. Hibernate is configured with `ddl-auto=validate`.

## Tests

```bash
mvn test
mvn verify
```

The budget regression test verifies the workbook baseline:

- Monthly income: ₹45,800
- Need budget: ₹22,900
- Want budget: ₹13,740
- Saving target: ₹9,160
- Weekly limit: ₹2,000

## API documentation

See [`docs/API.md`](docs/API.md) and [`docs/api.http`](docs/api.http).
