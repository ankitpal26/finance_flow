package com.financeflow.tracker.notification.domain;

public enum NotificationDeliveryStatus {
    PENDING,
    PROCESSING,
    ACCEPTED,
    QUEUED,
    SENT,
    DELIVERED,
    READ,
    FAILED,
    CANCELLED
}
