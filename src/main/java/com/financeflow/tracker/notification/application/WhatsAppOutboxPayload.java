package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.notification.domain.NotificationChannel;
import com.financeflow.tracker.notification.domain.NotificationType;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

public record WhatsAppOutboxPayload(
        NotificationChannel channel,
        NotificationType notificationType,
        UUID userId,
        LocalDate businessDate,
        LocalDate weekStart,
        YearMonth yearMonth,
        BudgetBucket budgetBucket,
        Integer threshold,
        UUID importId,
        UUID securityAuditEventId,
        String idempotencyKey
) {
    public static WhatsAppOutboxPayload whatsapp(NotificationType type, UUID userId, String idempotencyKey) {
        return new WhatsAppOutboxPayload(NotificationChannel.WHATSAPP, type, userId,
                null, null, null, null, null, null, null, idempotencyKey);
    }
}
