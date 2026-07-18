CREATE INDEX ix_expense_user_date
    ON expense (user_id, expense_date DESC, created_at DESC);

CREATE INDEX ix_expense_user_deleted_date
    ON expense (user_id, deleted_at, expense_date DESC, created_at DESC);

CREATE INDEX ix_expense_user_category_deleted_date
    ON expense (user_id, category_id, deleted_at, expense_date);

CREATE INDEX ix_expense_user_payment_deleted_date
    ON expense (user_id, payment_method_id, deleted_at, expense_date);

CREATE INDEX ix_expense_user_bucket_deleted_date
    ON expense (user_id, bucket_snapshot, deleted_at, expense_date);

CREATE INDEX ix_expense_category_user_active_sort
    ON expense_category (user_id, active, sort_order, name);

CREATE INDEX ix_payment_method_user_active_sort
    ON payment_method (user_id, active, sort_order, name);

CREATE INDEX ix_user_token_expiry
    ON user_token (expires_at, consumed_at);

CREATE INDEX ix_user_token_user_purpose
    ON user_token (user_id, purpose);

CREATE INDEX ix_security_audit_user_created
    ON security_audit_event (actor_user_id, created_at DESC);

CREATE INDEX ix_outbox_pending
    ON outbox_event (status, next_attempt_at, created_at);
