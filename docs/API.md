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

## Bank statement imports

Supported upload formats are CSV, XLS and XLSX. PDF statements, bank credentials, UPI PINs and OTPs are not collected or supported.

| Method | Path | Description |
|---|---|---|
| POST | `/imports/bank-statements/inspect` | Multipart `file`; returns headers, up to 10 sanitized sample rows and detected mapping |
| POST | `/imports/bank-statements/preview` | Multipart `file`, JSON part `mapping`, optional `accountLabel`; creates staging rows only |
| GET | `/imports` | List owned import batches |
| GET | `/imports/{importId}` | Get owned import summary |
| GET | `/imports/{importId}/rows` | Page and filter owned staging rows |
| PATCH | `/imports/{importId}/rows/{rowId}` | Review/update editable row fields with optimistic `version` |
| POST | `/imports/{importId}/bulk-update` | Include/exclude or set category, payment method, classification or channel |
| POST | `/imports/{importId}/commit` | Create canonical imported transactions and confirmed expense rows |
| DELETE | `/imports/{importId}` | Cancel an uncommitted import and delete staging rows |

Inspect response shape:

```json
{
  "fileName": "account-statement.xlsx",
  "fileType": "XLSX",
  "headers": ["Transaction Date", "Narration", "Reference No", "Debit", "Credit", "Balance"],
  "sampleRows": [
    {
      "Transaction Date": "18/07/2026",
      "Narration": "UPI-SWIGGY-abc@upi",
      "Reference No": "****9001",
      "Debit": "450.00",
      "Credit": "",
      "Balance": "12500.00"
    }
  ],
  "detectedMapping": {
    "transactionDateColumn": "Transaction Date",
    "narrationColumn": "Narration",
    "referenceNumberColumn": "Reference No",
    "debitAmountColumn": "Debit",
    "creditAmountColumn": "Credit",
    "balanceColumn": "Balance"
  },
  "mappingConfidence": {
    "transactionDateColumn": 0.98,
    "narrationColumn": 0.98
  },
  "overallConfidence": 0.94,
  "warnings": []
}
```

Mapping JSON fields:

```json
{
  "transactionDateColumn": "Transaction Date",
  "transactionTimeColumn": null,
  "transactionTimestampColumn": null,
  "valueDateColumn": null,
  "narrationColumn": "Narration",
  "referenceNumberColumn": "Reference No",
  "debitAmountColumn": "Debit",
  "creditAmountColumn": "Credit",
  "amountColumn": null,
  "directionColumn": null,
  "balanceColumn": "Balance",
  "paymentChannelColumn": null,
  "merchantNameColumn": null,
  "counterpartyVpaColumn": null,
  "accountLabel": "Primary HDFC",
  "currencyCode": "INR",
  "dateFormat": null,
  "decimalSeparator": ".",
  "thousandsSeparator": ",",
  "negativeAmountMeansDebit": false
}
```

Row update request:

```json
{
  "includeInCommit": true,
  "classification": "EXPENSE",
  "confirmedCategoryId": "category-uuid",
  "confirmedPaymentMethodId": "payment-method-uuid",
  "merchantName": "SWIGGY",
  "paymentChannel": "UPI",
  "rememberMerchantRule": true,
  "version": 0
}
```

Commit request and response:

```json
{
  "rowIds": ["row-uuid-1"],
  "createMerchantRules": true
}
```

```json
{
  "importId": "import-uuid",
  "status": "COMMITTED",
  "selectedRows": 20,
  "canonicalTransactionsCreated": 17,
  "createdExpenses": 14,
  "duplicatesSkipped": 2,
  "invalidRowsSkipped": 1,
  "nonExpenseRowsProcessed": 3,
  "merchantRulesCreated": 4
}
```

Duplicate detection uses canonical `imported_transaction` rows with `UNIQUE(user_id, deduplication_hash)`. Preview creates no expenses. Commit creates expenses only for selected debit rows classified as `EXPENSE` with owned confirmed category and payment method.

## Merchant rules

| Method | Path | Description |
|---|---|---|
| GET | `/merchant-rules` | List owned rules |
| POST | `/merchant-rules` | Create rule |
| GET | `/merchant-rules/{ruleId}` | Get owned rule |
| PATCH | `/merchant-rules/{ruleId}` | Update rule with optimistic `version` |
| DELETE | `/merchant-rules/{ruleId}` | Soft deactivate rule |

Rule requests never include `userId` and do not support regular expressions.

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

Import-specific error codes include:

```text
UNSUPPORTED_STATEMENT_FILE
STATEMENT_FILE_TOO_LARGE
STATEMENT_FILE_EMPTY
STATEMENT_FILE_ENCRYPTED
STATEMENT_PARSE_FAILED
STATEMENT_HEADERS_NOT_FOUND
STATEMENT_MAPPING_INVALID
STATEMENT_ROW_LIMIT_EXCEEDED
IMPORT_NOT_FOUND
IMPORT_ALREADY_COMMITTED
IMPORT_ROW_INVALID
IMPORT_CATEGORY_REQUIRED
IMPORT_PAYMENT_METHOD_REQUIRED
IMPORT_COMMIT_CONFLICT
```

## Notifications

All notification APIs require the authenticated session cookie. Unsafe requests require the normal `X-XSRF-TOKEN` header.

| Method | Path | Description |
|---|---|---|
| GET | `/notification-capabilities` | Safe WhatsApp provider availability, Sandbox flag, masked sender, join code and service-window hours |
| GET | `/notification-preferences` | Current user's notification preferences with masked WhatsApp number only |
| PUT | `/notification-preferences` | Update enabled flags, schedule times, weekday, timezone and optimistic `version` |
| POST | `/notification-preferences/whatsapp/opt-in` | Store encrypted WhatsApp number after explicit consent |
| POST | `/notification-preferences/whatsapp/opt-out` | Disable WhatsApp, set `OPTED_OUT`, cancel pending unsent WhatsApp work |
| POST | `/notification-preferences/whatsapp/test` | Queue a test notification using a client idempotency key |
| GET | `/notification-deliveries` | Current user's delivery history |
| GET | `/notification-deliveries/{deliveryId}` | Current user's single delivery |

Opt-in request:

```json
{
  "phoneNumber": "+919876543210",
  "consentAccepted": true,
  "consentTextVersion": "WHATSAPP_CONSENT_V1",
  "dailySummaryEnabled": true,
  "dailySummaryTime": "21:00",
  "timezone": "Asia/Kolkata"
}
```

Preference response:

```json
{
  "whatsappConfigured": true,
  "whatsappPhoneMasked": "+91******3210",
  "whatsappStatus": "ACTIVE",
  "whatsappEnabled": true,
  "dailySummaryEnabled": true,
  "dailySummaryTime": "21:00",
  "weeklySummaryEnabled": true,
  "weeklySummaryDay": "SUNDAY",
  "weeklySummaryTime": "20:00",
  "budgetAlertEnabled": true,
  "importAlertEnabled": true,
  "securityAlertEnabled": true,
  "timezone": "Asia/Kolkata",
  "serviceWindowOpenUntil": "2026-07-20T22:15:00Z",
  "lastTestMessageAt": "2026-07-20T10:30:00Z",
  "version": 3
}
```

Test request:

```json
{
  "idempotencyKey": "client-generated-uuid"
}
```

```json
{
  "deliveryId": "delivery-uuid",
  "status": "PENDING",
  "message": "The test notification was queued."
}
```

Twilio webhooks are not browser-session APIs. They are exact POST form endpoints, are excluded from CSRF only for those exact paths, and require a valid `X-Twilio-Signature`:

| Method | Path | Description |
|---|---|---|
| POST | `/webhooks/twilio/whatsapp/status` | Twilio delivery status callback |
| POST | `/webhooks/twilio/whatsapp/inbound` | Inbound WhatsApp messages and STOP opt-out |

Notification-specific error codes include:

```text
WHATSAPP_DISABLED
WHATSAPP_NOT_CONFIGURED
WHATSAPP_INVALID_PHONE
WHATSAPP_CONSENT_REQUIRED
WHATSAPP_ALREADY_OPTED_OUT
WHATSAPP_SANDBOX_NOT_JOINED
WHATSAPP_SERVICE_WINDOW_CLOSED
WHATSAPP_TEMPLATE_REQUIRED
WHATSAPP_CONTENT_SID_MISSING
WHATSAPP_RATE_LIMITED
WHATSAPP_PROVIDER_UNAVAILABLE
WHATSAPP_DELIVERY_FAILED
WHATSAPP_SIGNATURE_INVALID
NOTIFICATION_PREFERENCE_CONFLICT
NOTIFICATION_DELIVERY_NOT_FOUND
```
