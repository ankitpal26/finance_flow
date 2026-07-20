package com.financeflow.tracker.notification.api.dto;

import com.financeflow.tracker.notification.domain.NotificationChannel;
import com.financeflow.tracker.notification.domain.NotificationDelivery;
import com.financeflow.tracker.notification.domain.NotificationDeliveryStatus;
import com.financeflow.tracker.notification.domain.NotificationType;

import java.time.Instant;
import java.util.UUID;

public record NotificationDeliveryResponse(
        UUID id,
        NotificationChannel channel,
        NotificationType notificationType,
        String templateKey,
        String provider,
        String providerMessageId,
        String recipientLast4,
        NotificationDeliveryStatus status,
        int attempts,
        Instant nextAttemptAt,
        String lastErrorCode,
        String lastErrorMessage,
        Instant createdAt,
        Instant acceptedAt,
        Instant sentAt,
        Instant deliveredAt,
        Instant readAt,
        Instant failedAt,
        Instant cancelledAt
) {
    public static NotificationDeliveryResponse from(NotificationDelivery delivery) {
        return new NotificationDeliveryResponse(
                delivery.getId(),
                delivery.getChannel(),
                delivery.getNotificationType(),
                delivery.getTemplateKey(),
                delivery.getProvider(),
                delivery.getProviderMessageId(),
                delivery.getRecipientLast4(),
                delivery.getStatus(),
                delivery.getAttempts(),
                delivery.getNextAttemptAt(),
                delivery.getLastErrorCode(),
                delivery.getLastErrorMessage(),
                delivery.getCreatedAt(),
                delivery.getAcceptedAt(),
                delivery.getSentAt(),
                delivery.getDeliveredAt(),
                delivery.getReadAt(),
                delivery.getFailedAt(),
                delivery.getCancelledAt()
        );
    }
}
