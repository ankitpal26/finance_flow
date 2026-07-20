package com.financeflow.tracker.notification.whatsapp;

import com.financeflow.tracker.notification.domain.NotificationDeliveryStatus;

public final class TwilioStatusMapper {
    private TwilioStatusMapper() {}

    public static NotificationDeliveryStatus map(String providerStatus) {
        if (providerStatus == null || providerStatus.isBlank()) {
            return NotificationDeliveryStatus.ACCEPTED;
        }
        return switch (providerStatus.strip().toLowerCase()) {
            case "accepted", "scheduled" -> NotificationDeliveryStatus.ACCEPTED;
            case "queued", "sending" -> NotificationDeliveryStatus.QUEUED;
            case "sent" -> NotificationDeliveryStatus.SENT;
            case "delivered" -> NotificationDeliveryStatus.DELIVERED;
            case "read" -> NotificationDeliveryStatus.READ;
            case "failed", "undelivered" -> NotificationDeliveryStatus.FAILED;
            case "canceled", "cancelled" -> NotificationDeliveryStatus.CANCELLED;
            default -> NotificationDeliveryStatus.ACCEPTED;
        };
    }
}
