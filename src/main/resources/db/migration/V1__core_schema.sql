CREATE TABLE app_user (
    id UUID PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    email_normalized VARCHAR(320) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    status VARCHAR(40) NOT NULL,
    email_verified_at TIMESTAMPTZ,
    failed_login_count INTEGER NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_app_user_email_normalized UNIQUE (email_normalized),
    CONSTRAINT ck_app_user_status CHECK (status IN ('PENDING_VERIFICATION', 'ACTIVE', 'LOCKED', 'DISABLED', 'DELETION_PENDING')),
    CONSTRAINT ck_app_user_failed_login_count CHECK (failed_login_count >= 0)
);

CREATE TABLE user_role (
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    role VARCHAR(32) NOT NULL,
    PRIMARY KEY (user_id, role),
    CONSTRAINT ck_user_role CHECK (role IN ('USER', 'ADMIN'))
);

CREATE TABLE user_token (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    purpose VARCHAR(40) NOT NULL,
    token_hash CHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_user_token_purpose CHECK (purpose IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET'))
);

CREATE TABLE user_financial_setting (
    user_id UUID PRIMARY KEY REFERENCES app_user(id) ON DELETE CASCADE,
    base_year INTEGER NOT NULL,
    base_monthly_income NUMERIC(19,2) NOT NULL,
    annual_growth_percent NUMERIC(7,4) NOT NULL,
    needs_percent NUMERIC(7,4) NOT NULL,
    wants_percent NUMERIC(7,4) NOT NULL,
    savings_percent NUMERIC(7,4) NOT NULL,
    weekly_limit NUMERIC(19,2) NOT NULL,
    currency_code CHAR(3) NOT NULL,
    timezone VARCHAR(80) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_financial_income CHECK (base_monthly_income >= 0),
    CONSTRAINT ck_financial_growth CHECK (annual_growth_percent >= 0),
    CONSTRAINT ck_financial_percentages CHECK (
        needs_percent >= 0 AND wants_percent >= 0 AND savings_percent >= 0
        AND needs_percent + wants_percent + savings_percent = 100
    ),
    CONSTRAINT ck_financial_weekly_limit CHECK (weekly_limit >= 0)
);

CREATE TABLE annual_financial_plan (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    plan_year INTEGER NOT NULL,
    monthly_income NUMERIC(19,2) NOT NULL,
    needs_percent NUMERIC(7,4) NOT NULL,
    wants_percent NUMERIC(7,4) NOT NULL,
    savings_percent NUMERIC(7,4) NOT NULL,
    weekly_limit NUMERIC(19,2) NOT NULL,
    source VARCHAR(24) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_annual_plan_user_year UNIQUE (user_id, plan_year),
    CONSTRAINT ck_annual_plan_income CHECK (monthly_income >= 0),
    CONSTRAINT ck_annual_plan_percentages CHECK (
        needs_percent >= 0 AND wants_percent >= 0 AND savings_percent >= 0
        AND needs_percent + wants_percent + savings_percent = 100
    ),
    CONSTRAINT ck_annual_plan_weekly_limit CHECK (weekly_limit >= 0),
    CONSTRAINT ck_annual_plan_source CHECK (source IN ('PROJECTED', 'MANUAL'))
);

CREATE TABLE expense_category (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    budget_bucket VARCHAR(16) NOT NULL,
    color VARCHAR(16) NOT NULL,
    icon VARCHAR(60),
    sort_order INTEGER NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_expense_category_user_id_id UNIQUE (user_id, id),
    CONSTRAINT ck_expense_category_bucket CHECK (budget_bucket IN ('NEED', 'WANT', 'SAVING')),
    CONSTRAINT ck_expense_category_sort CHECK (sort_order >= 0)
);
CREATE UNIQUE INDEX uq_expense_category_user_name ON expense_category (user_id, lower(name));

CREATE TABLE payment_method (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    method_type VARCHAR(32) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_payment_method_user_id_id UNIQUE (user_id, id),
    CONSTRAINT ck_payment_method_type CHECK (method_type IN ('CREDIT_CARD', 'DEBIT_CARD', 'UPI', 'CASH', 'BANK_TRANSFER', 'OTHER')),
    CONSTRAINT ck_payment_method_sort CHECK (sort_order >= 0)
);
CREATE UNIQUE INDEX uq_payment_method_user_name ON payment_method (user_id, lower(name));

CREATE TABLE expense (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    expense_date DATE NOT NULL,
    description VARCHAR(200) NOT NULL,
    category_id UUID NOT NULL,
    payment_method_id UUID NOT NULL,
    bucket_snapshot VARCHAR(16) NOT NULL,
    amount NUMERIC(19,2) NOT NULL,
    currency_code CHAR(3) NOT NULL,
    notes VARCHAR(2000),
    source VARCHAR(20) NOT NULL,
    client_request_id VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_expense_category_tenant FOREIGN KEY (user_id, category_id)
        REFERENCES expense_category(user_id, id),
    CONSTRAINT fk_expense_payment_tenant FOREIGN KEY (user_id, payment_method_id)
        REFERENCES payment_method(user_id, id),
    CONSTRAINT uq_expense_user_client_request UNIQUE (user_id, client_request_id),
    CONSTRAINT ck_expense_amount CHECK (amount > 0),
    CONSTRAINT ck_expense_bucket CHECK (bucket_snapshot IN ('NEED', 'WANT', 'SAVING')),
    CONSTRAINT ck_expense_source CHECK (source IN ('WEB', 'IMPORT', 'API'))
);

CREATE TABLE security_audit_event (
    id UUID PRIMARY KEY,
    actor_user_id UUID REFERENCES app_user(id) ON DELETE SET NULL,
    event_type VARCHAR(80) NOT NULL,
    result VARCHAR(20) NOT NULL,
    entity_type VARCHAR(80),
    entity_id VARCHAR(100),
    ip_address VARCHAR(64),
    user_agent VARCHAR(500),
    metadata_json TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_security_audit_result CHECK (result IN ('SUCCESS', 'FAILURE', 'DENIED'))
);

CREATE TABLE outbox_event (
    id UUID PRIMARY KEY,
    event_type VARCHAR(80) NOT NULL,
    payload_json TEXT NOT NULL,
    status VARCHAR(20) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_error VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at TIMESTAMPTZ,
    CONSTRAINT ck_outbox_status CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'FAILED')),
    CONSTRAINT ck_outbox_attempts CHECK (attempts >= 0)
);

CREATE TABLE spring_session (
    primary_id CHAR(36) NOT NULL,
    session_id CHAR(36) NOT NULL,
    creation_time BIGINT NOT NULL,
    last_access_time BIGINT NOT NULL,
    max_inactive_interval INTEGER NOT NULL,
    expiry_time BIGINT NOT NULL,
    principal_name VARCHAR(320),
    CONSTRAINT spring_session_pk PRIMARY KEY (primary_id)
);
CREATE UNIQUE INDEX spring_session_ix1 ON spring_session (session_id);
CREATE INDEX spring_session_ix2 ON spring_session (expiry_time);
CREATE INDEX spring_session_ix3 ON spring_session (principal_name);

CREATE TABLE spring_session_attributes (
    session_primary_id CHAR(36) NOT NULL,
    attribute_name VARCHAR(200) NOT NULL,
    attribute_bytes BYTEA NOT NULL,
    CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name),
    CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id)
        REFERENCES spring_session(primary_id) ON DELETE CASCADE
);
