CREATE INDEX ix_expense_user_date_active
    ON expense (user_id, expense_date DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX ix_expense_user_category_date_active
    ON expense (user_id, category_id, expense_date)
    WHERE deleted_at IS NULL;

CREATE INDEX ix_expense_user_payment_date_active
    ON expense (user_id, payment_method_id, expense_date)
    WHERE deleted_at IS NULL;

CREATE INDEX ix_expense_user_bucket_date_active
    ON expense (user_id, bucket_snapshot, expense_date)
    WHERE deleted_at IS NULL;

CREATE INDEX ix_user_token_expiry ON user_token (expires_at);
CREATE INDEX ix_security_audit_user_created ON security_audit_event (actor_user_id, created_at DESC);
CREATE INDEX ix_outbox_pending ON outbox_event (status, next_attempt_at, created_at);
