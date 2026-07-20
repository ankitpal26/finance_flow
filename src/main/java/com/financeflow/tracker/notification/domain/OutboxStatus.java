package com.financeflow.tracker.notification.domain;

public enum OutboxStatus {
    PENDING,
    PROCESSING,
    SENT,
    FAILED,
    CANCELLED
}
