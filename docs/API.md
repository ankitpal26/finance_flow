# Finance Flow API reference

Base path: `/api/v1`

All request and response bodies are JSON unless noted. Authenticated browser requests use the server-side session cookie. Every unsafe request must include the CSRF header returned by `/auth/csrf`.

## Authentication

| Method | Path | Access | Description |
|---|---|---|---|
| GET | `/auth/csrf` | Public | Create/return CSRF token |
| POST | `/auth/register` | Public | Register with email, display name and password |
| POST | `/auth/verify-email` | Public | Consume email-verification token |
| POST | `/auth/resend-verification` | Public | Request another verification email |
| POST | `/auth/login` | Public | Authenticate and create session |
| POST | `/auth/logout` | Authenticated | Invalidate current session |
| GET | `/auth/me` | Authenticated | Current principal |
| POST | `/auth/forgot-password` | Public | Request password reset |
| POST | `/auth/reset-password` | Public | Consume password-reset token |
| POST | `/auth/change-password` | Authenticated | Reauthenticate and change password |
| GET | `/auth/sessions` | Authenticated | List active sessions |
| DELETE | `/auth/sessions/{sessionId}` | Authenticated | Revoke one session |
| DELETE | `/auth/sessions/others` | Authenticated | Revoke every other session |

## Profile and security

| Method | Path | Description |
|---|---|---|
| GET | `/users/me` | Profile |
| PATCH | `/users/me` | Change display name |
| GET | `/users/me/export` | Download account JSON |
| DELETE | `/users/me` | Request account deletion after password confirmation |
| GET | `/security/events?page=0&size=25` | Paginated security audit history |

## Setup and plans

| Method | Path | Description |
|---|---|---|
| GET | `/setup` | Composite settings, plans, categories and payment methods |
| GET | `/financial-settings` | Current financial settings |
| PUT | `/financial-settings` | Replace settings |
| GET | `/annual-plans?startYear=2026&count=5` | Projection/list |
| GET | `/annual-plans/{year}` | One year plan |
| PUT | `/annual-plans/{year}` | Save a manual year plan |
| POST | `/annual-plans/regenerate?startYear=2026&count=5` | Regenerate projected plans |

## Categories

| Method | Path | Description |
|---|---|---|
| GET | `/categories?active=true` | List categories |
| POST | `/categories` | Create category |
| GET | `/categories/{id}` | Get owned category |
| PUT | `/categories/{id}` | Replace category |
| DELETE | `/categories/{id}` | Deactivate category |

## Payment methods

| Method | Path | Description |
|---|---|---|
| GET | `/payment-methods?active=true` | List payment methods |
| POST | `/payment-methods` | Create payment method |
| GET | `/payment-methods/{id}` | Get owned payment method |
| PUT | `/payment-methods/{id}` | Replace payment method |
| DELETE | `/payment-methods/{id}` | Deactivate payment method |

## Expenses

| Method | Path | Description |
|---|---|---|
| GET | `/expenses` | Search, filter, sort and paginate |
| POST | `/expenses` | Create one expense; supports `Idempotency-Key` |
| POST | `/expenses/bulk` | Create up to 100 expenses |
| GET | `/expenses/{id}` | Get owned expense |
| PATCH | `/expenses/{id}` | Update with optimistic-lock `version` |
| DELETE | `/expenses/{id}` | Soft-delete |
| GET | `/expenses/export.csv` | Download filtered CSV |

Expense list query parameters:

```text
from, to, categoryId, paymentMethodId, bucket, query,
page, size, sortBy, direction
```

`to` is exclusive. Allowed sort fields are constrained by the backend.

## Reports

| Method | Path | Description |
|---|---|---|
| GET | `/reports/dashboard?year=2026&month=6` | KPI, budgets, categories and recent transactions |
| GET | `/reports/weekly?from=2026-04-01&to=2026-07-01` | Weekly totals and weekly-limit ratios |
| GET | `/reports/monthly?year=2026&month=6` | Daily totals, categories, budgets and score |
| GET | `/reports/yearly-calendar?year=2026` | Daily heatmap values |
| GET | `/reports/budget-vs-actual?year=2026&month=6` | Monthly budget comparison |
| GET | `/reports/category-summary?from=2026-06-01&to=2026-07-01` | Category totals |

## Error format

Errors use `application/problem+json`:

```json
{
  "type": "https://financeflow.local/problems/validation-error",
  "title": "Bad Request",
  "status": 400,
  "detail": "Request validation failed",
  "code": "VALIDATION_ERROR",
  "path": "/api/v1/expenses",
  "requestId": "a-request-id",
  "errors": {
    "amount": "must be greater than 0.00"
  }
}
```

Cross-user records are returned as `404` rather than exposing their existence.
