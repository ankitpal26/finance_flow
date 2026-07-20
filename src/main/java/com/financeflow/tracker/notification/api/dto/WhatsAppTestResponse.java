package com.financeflow.tracker.notification.api.dto;

import com.financeflow.tracker.notification.domain.NotificationDeliveryStatus;

import java.util.UUID;

public record WhatsAppTestResponse(
        UUID deliveryId,
        NotificationDeliveryStatus status,
        String message
) {}
