CREATE TABLE statement_import_batch (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    account_label VARCHAR(100),
    original_file_name VARCHAR(255) NOT NULL,
    file_type VARCHAR(20) NOT NULL,
    file_sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    parser_name VARCHAR(100) NOT NULL,
    status VARCHAR(30) NOT NULL,
    column_mapping_json JSON,
    total_rows INT NOT NULL DEFAULT 0,
    valid_rows INT NOT NULL DEFAULT 0,
    invalid_rows INT NOT NULL DEFAULT 0,
    duplicate_rows INT NOT NULL DEFAULT 0,
    selected_rows INT NOT NULL DEFAULT 0,
    committed_rows INT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    committed_at DATETIME(6),
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_statement_import_batch_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT ck_statement_import_batch_file_type CHECK (file_type IN ('CSV', 'XLS', 'XLSX')),
    CONSTRAINT ck_statement_import_batch_status CHECK (status IN (
        'PREVIEW_READY', 'COMMITTING', 'COMMITTED', 'PARTIALLY_COMMITTED', 'FAILED', 'CANCELLED'
    )),
    CONSTRAINT ck_statement_import_batch_counts CHECK (
        total_rows >= 0 AND valid_rows >= 0 AND invalid_rows >= 0
        AND duplicate_rows >= 0 AND selected_rows >= 0 AND committed_rows >= 0
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX ix_statement_import_batch_user_created
    ON statement_import_batch (user_id, created_at DESC);

CREATE INDEX ix_statement_import_batch_user_status_created
    ON statement_import_batch (user_id, status, created_at DESC);

CREATE INDEX ix_statement_import_batch_user_file_hash
    ON statement_import_batch (user_id, file_sha256);

CREATE TABLE statement_import_row (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    import_batch_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    `row_number` INT NOT NULL,
    transaction_date DATE NOT NULL,
    transaction_timestamp DATETIME(6),
    value_date DATE,
    direction VARCHAR(10) NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    currency_code CHAR(3) NOT NULL DEFAULT 'INR',
    payment_channel VARCHAR(30),
    narration VARCHAR(1000),
    reference_number VARCHAR(200),
    merchant_name VARCHAR(250),
    counterparty_vpa VARCHAR(250),
    balance_after_transaction DECIMAL(19,2),
    classification VARCHAR(40) NOT NULL,
    review_status VARCHAR(30) NOT NULL,
    include_in_commit BOOLEAN NOT NULL DEFAULT TRUE,
    suggested_category_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    confirmed_category_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    suggested_payment_method_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    confirmed_payment_method_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    confidence_score DECIMAL(5,4),
    deduplication_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    deduplication_strength VARCHAR(20) NOT NULL,
    duplicate_transaction_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    validation_error VARCHAR(1000),
    remember_merchant_rule BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_statement_import_row_batch_row UNIQUE (import_batch_id, `row_number`),
    CONSTRAINT fk_statement_import_row_batch FOREIGN KEY (import_batch_id) REFERENCES statement_import_batch(id) ON DELETE CASCADE,
    CONSTRAINT fk_statement_import_row_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_statement_import_row_suggested_category FOREIGN KEY (suggested_category_id) REFERENCES expense_category(id),
    CONSTRAINT fk_statement_import_row_confirmed_category FOREIGN KEY (confirmed_category_id) REFERENCES expense_category(id),
    CONSTRAINT fk_statement_import_row_suggested_payment FOREIGN KEY (suggested_payment_method_id) REFERENCES payment_method(id),
    CONSTRAINT fk_statement_import_row_confirmed_payment FOREIGN KEY (confirmed_payment_method_id) REFERENCES payment_method(id),
    CONSTRAINT ck_statement_import_row_row_number CHECK (`row_number` > 0),
    CONSTRAINT ck_statement_import_row_amount CHECK (amount > 0),
    CONSTRAINT ck_statement_import_row_direction CHECK (direction IN ('DEBIT', 'CREDIT')),
    CONSTRAINT ck_statement_import_row_review_status CHECK (review_status IN (
        'READY', 'NEEDS_REVIEW', 'DUPLICATE', 'INVALID', 'CONFIRMED', 'IGNORED', 'COMMITTED'
    )),
    CONSTRAINT ck_statement_import_row_classification CHECK (classification IN (
        'EXPENSE', 'TRANSFER', 'REFUND', 'INCOME', 'INVESTMENT',
        'LOAN_PAYMENT', 'CREDIT_CARD_PAYMENT', 'CASH_WITHDRAWAL', 'UNKNOWN'
    )),
    CONSTRAINT ck_statement_import_row_channel CHECK (payment_channel IS NULL OR payment_channel IN (
        'UPI', 'CARD', 'CASH', 'ATM', 'IMPS', 'NEFT', 'RTGS',
        'BANK_TRANSFER', 'AUTO_DEBIT', 'CHEQUE', 'OTHER', 'UNKNOWN'
    )),
    CONSTRAINT ck_statement_import_row_dedup_strength CHECK (deduplication_strength IN ('STRONG', 'MEDIUM', 'WEAK')),
    CONSTRAINT ck_statement_import_row_confidence CHECK (confidence_score IS NULL OR confidence_score BETWEEN 0 AND 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX ix_statement_import_row_user_status_date
    ON statement_import_row (user_id, review_status, transaction_date);

CREATE INDEX ix_statement_import_row_batch_status_row
    ON statement_import_row (import_batch_id, review_status, `row_number`);

CREATE INDEX ix_statement_import_row_user_dedup_hash
    ON statement_import_row (user_id, deduplication_hash);

CREATE TABLE imported_transaction (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    source VARCHAR(30) NOT NULL,
    account_label VARCHAR(100),
    deduplication_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    deduplication_strength VARCHAR(20) NOT NULL,
    transaction_date DATE NOT NULL,
    transaction_timestamp DATETIME(6),
    direction VARCHAR(10) NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    currency_code CHAR(3) NOT NULL DEFAULT 'INR',
    payment_channel VARCHAR(30),
    narration VARCHAR(1000),
    reference_number VARCHAR(200),
    merchant_name VARCHAR(250),
    counterparty_vpa VARCHAR(250),
    classification VARCHAR(40) NOT NULL,
    category_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    payment_method_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    source_import_batch_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    source_import_row_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_imported_transaction_user_hash UNIQUE (user_id, deduplication_hash),
    CONSTRAINT uq_imported_transaction_source_row UNIQUE (source_import_row_id),
    CONSTRAINT fk_imported_transaction_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_imported_transaction_category FOREIGN KEY (category_id) REFERENCES expense_category(id),
    CONSTRAINT fk_imported_transaction_payment FOREIGN KEY (payment_method_id) REFERENCES payment_method(id),
    CONSTRAINT fk_imported_transaction_batch FOREIGN KEY (source_import_batch_id) REFERENCES statement_import_batch(id),
    CONSTRAINT fk_imported_transaction_row FOREIGN KEY (source_import_row_id) REFERENCES statement_import_row(id),
    CONSTRAINT ck_imported_transaction_source CHECK (source IN ('BANK_STATEMENT')),
    CONSTRAINT ck_imported_transaction_amount CHECK (amount > 0),
    CONSTRAINT ck_imported_transaction_direction CHECK (direction IN ('DEBIT', 'CREDIT')),
    CONSTRAINT ck_imported_transaction_classification CHECK (classification IN (
        'EXPENSE', 'TRANSFER', 'REFUND', 'INCOME', 'INVESTMENT',
        'LOAN_PAYMENT', 'CREDIT_CARD_PAYMENT', 'CASH_WITHDRAWAL', 'UNKNOWN'
    )),
    CONSTRAINT ck_imported_transaction_channel CHECK (payment_channel IS NULL OR payment_channel IN (
        'UPI', 'CARD', 'CASH', 'ATM', 'IMPS', 'NEFT', 'RTGS',
        'BANK_TRANSFER', 'AUTO_DEBIT', 'CHEQUE', 'OTHER', 'UNKNOWN'
    )),
    CONSTRAINT ck_imported_transaction_dedup_strength CHECK (deduplication_strength IN ('STRONG', 'MEDIUM', 'WEAK'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE statement_import_row
    ADD CONSTRAINT fk_statement_import_row_duplicate_transaction
        FOREIGN KEY (duplicate_transaction_id) REFERENCES imported_transaction(id);

CREATE TABLE merchant_category_rule (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    rule_name VARCHAR(150) NOT NULL,
    match_field VARCHAR(30) NOT NULL,
    match_type VARCHAR(30) NOT NULL,
    match_value VARCHAR(250) NOT NULL,
    normalized_match_value VARCHAR(250) NOT NULL,
    classification VARCHAR(40) NOT NULL,
    category_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    payment_method_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    payment_channel VARCHAR(30),
    priority INT NOT NULL DEFAULT 100,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    times_used INT NOT NULL DEFAULT 0,
    active_rule_signature VARCHAR(350) GENERATED ALWAYS AS (
        CASE WHEN active THEN CONCAT(match_field, '|', match_type, '|', normalized_match_value) ELSE NULL END
    ) STORED,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uq_merchant_rule_active_signature UNIQUE (user_id, active_rule_signature),
    CONSTRAINT fk_merchant_rule_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_merchant_rule_category FOREIGN KEY (category_id) REFERENCES expense_category(id),
    CONSTRAINT fk_merchant_rule_payment FOREIGN KEY (payment_method_id) REFERENCES payment_method(id),
    CONSTRAINT ck_merchant_rule_match_field CHECK (match_field IN (
        'MERCHANT_NAME', 'NARRATION', 'COUNTERPARTY_VPA', 'REFERENCE_NUMBER', 'PAYMENT_CHANNEL'
    )),
    CONSTRAINT ck_merchant_rule_match_type CHECK (match_type IN ('EXACT', 'CONTAINS', 'STARTS_WITH', 'ENDS_WITH')),
    CONSTRAINT ck_merchant_rule_classification CHECK (classification IN (
        'EXPENSE', 'TRANSFER', 'REFUND', 'INCOME', 'INVESTMENT',
        'LOAN_PAYMENT', 'CREDIT_CARD_PAYMENT', 'CASH_WITHDRAWAL', 'UNKNOWN'
    )),
    CONSTRAINT ck_merchant_rule_channel CHECK (payment_channel IS NULL OR payment_channel IN (
        'UPI', 'CARD', 'CASH', 'ATM', 'IMPS', 'NEFT', 'RTGS',
        'BANK_TRANSFER', 'AUTO_DEBIT', 'CHEQUE', 'OTHER', 'UNKNOWN'
    )),
    CONSTRAINT ck_merchant_rule_priority CHECK (priority >= 0),
    CONSTRAINT ck_merchant_rule_times_used CHECK (times_used >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE INDEX ix_merchant_rule_user_active_priority
    ON merchant_category_rule (user_id, active, priority);

CREATE INDEX ix_merchant_rule_user_normalized_value
    ON merchant_category_rule (user_id, normalized_match_value);

ALTER TABLE expense
    ADD COLUMN source_transaction_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    ADD COLUMN auto_categorized BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN category_confidence DECIMAL(5,4);

ALTER TABLE expense
    DROP CHECK ck_expense_source;

ALTER TABLE expense
    ADD CONSTRAINT ck_expense_source CHECK (source IN ('WEB', 'IMPORT', 'API', 'BANK_STATEMENT')),
    ADD CONSTRAINT fk_expense_source_transaction FOREIGN KEY (source_transaction_id) REFERENCES imported_transaction(id),
    ADD CONSTRAINT ck_expense_category_confidence CHECK (category_confidence IS NULL OR category_confidence BETWEEN 0 AND 1);

CREATE UNIQUE INDEX uq_expense_source_transaction
    ON expense (source_transaction_id);
