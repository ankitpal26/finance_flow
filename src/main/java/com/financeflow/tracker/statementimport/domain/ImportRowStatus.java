package com.financeflow.tracker.statementimport.domain;

public enum ImportRowStatus {
    READY,
    NEEDS_REVIEW,
    DUPLICATE,
    INVALID,
    CONFIRMED,
    IGNORED,
    COMMITTED
}
