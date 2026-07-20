ALTER TABLE outbox_event
    ADD COLUMN idempotency_key VARCHAR(255),
    ADD COLUMN processing_started_at DATETIME(6),
    ADD COLUMN processing_lease_until DATETIME(6);

CREATE UNIQUE INDEX uq_outbox_event_idempotency_key
    ON outbox_event (idempotency_key);

ALTER TABLE outbox_event
    DROP CHECK ck_outbox_status;

ALTER TABLE outbox_event
    ADD CONSTRAINT ck_outbox_status CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'FAILED', 'CANCELLED'));

CREATE TABLE user_notification_preference (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,

    whatsapp_phone_ciphertext TEXT,
    whatsapp_phone_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin,
    whatsapp_phone_last4 VARCHAR(4),

    whatsapp_status VARCHAR(30) NOT NULL,
    whatsapp_enabled BOOLEAN NOT NULL DEFAULT FALSE,

    daily_summary_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    weekly_summary_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    budget_alert_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    import_alert_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    security_alert_enabled BOOLEAN NOT NULL DEFAULT TRUE,

    daily_summary_time TIME DEFAULT '21:00:00',
    weekly_summary_day VARCHAR(10) DEFAULT 'SUNDAY',
    weekly_summary_time TIME DEFAULT '20:00:00',
    timezone VARCHAR(50) NOT NULL DEFAULT 'Asia/Kolkata',

    whatsapp_opted_in_at DATETIME(6),
    whatsapp_opt_in_source VARCHAR(50),
    consent_text_version VARCHAR(50),
    whatsapp_opted_out_at DATETIME(6),

    last_inbound_at DATETIME(6),
    service_window_expires_at DATETIME(6),
    last_test_message_at DATETIME(6),

    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,

    PRIMARY KEY (id),
    CONSTRAINT uq_user_notification_preference_user UNIQUE (user_id),
    CONSTRAINT fk_user_notification_preference_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT ck_user_notification_preference_status CHECK (
        whatsapp_status IN ('NOT_CONFIGURED', 'PENDING', 'ACTIVE', 'SUSPENDED', 'OPTED_OUT', 'DELIVERY_FAILED')
    ),
    CONSTRAINT ck_user_notification_preference_weekday CHECK (
        weekly_summary_day IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX ix_user_notification_preference_phone_hash
    ON user_notification_preference (whatsapp_phone_hash);

CREATE INDEX ix_user_notification_preference_whatsapp_enabled_status
    ON user_notification_preference (whatsapp_enabled, whatsapp_status);

CREATE TABLE notification_delivery (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    outbox_event_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,

    channel VARCHAR(20) NOT NULL,
    notification_type VARCHAR(50) NOT NULL,
    template_key VARCHAR(100),
    provider VARCHAR(30) NOT NULL,

    provider_message_id VARCHAR(200),
    recipient_last4 VARCHAR(4),

    status VARCHAR(30) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(6),

    idempotency_key VARCHAR(255) NOT NULL,

    last_error_code VARCHAR(100),
    last_error_message VARCHAR(500),

    provider_status_updated_at DATETIME(6),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    accepted_at DATETIME(6),
    sent_at DATETIME(6),
    delivered_at DATETIME(6),
    read_at DATETIME(6),
    failed_at DATETIME(6),
    cancelled_at DATETIME(6),
    version BIGINT NOT NULL DEFAULT 0,

    PRIMARY KEY (id),
    CONSTRAINT uq_notification_delivery_idempotency UNIQUE (idempotency_key),
    CONSTRAINT uq_notification_delivery_provider_message UNIQUE (provider, provider_message_id),
    CONSTRAINT fk_notification_delivery_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_notification_delivery_outbox FOREIGN KEY (outbox_event_id) REFERENCES outbox_event(id) ON DELETE SET NULL,
    CONSTRAINT ck_notification_delivery_channel CHECK (channel IN ('EMAIL', 'WHATSAPP')),
    CONSTRAINT ck_notification_delivery_type CHECK (
        notification_type IN (
            'TEST_WHATSAPP', 'DAILY_EXPENSE_SUMMARY', 'WEEKLY_EXPENSE_SUMMARY',
            'BUDGET_THRESHOLD_ALERT', 'IMPORT_REVIEW_READY',
            'SECURITY_LOGIN_ALERT', 'PASSWORD_CHANGED_ALERT'
        )
    ),
    CONSTRAINT ck_notification_delivery_status CHECK (
        status IN ('PENDING', 'PROCESSING', 'ACCEPTED', 'QUEUED', 'SENT', 'DELIVERED', 'READ', 'FAILED', 'CANCELLED')
    ),
    CONSTRAINT ck_notification_delivery_attempts CHECK (attempts >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX ix_notification_delivery_user_created
    ON notification_delivery (user_id, created_at);

CREATE INDEX ix_notification_delivery_status_next_created
    ON notification_delivery (status, next_attempt_at, created_at);

CREATE INDEX ix_notification_delivery_provider_message
    ON notification_delivery (provider_message_id);
