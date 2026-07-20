package com.financeflow.tracker.statementimport.domain;

public enum StatementImportStatus {
    PREVIEW_READY,
    COMMITTING,
    COMMITTED,
    PARTIALLY_COMMITTED,
    FAILED,
    CANCELLED
}
