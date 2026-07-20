package com.financeflow.tracker.notification.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.financeflow.tracker.notification.domain.UserNotificationPreference;
import com.financeflow.tracker.notification.domain.WhatsAppPreferenceStatus;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;

public record NotificationPreferenceResponse(
        boolean whatsappConfigured,
        String whatsappPhoneMasked,
        WhatsAppPreferenceStatus whatsappStatus,
        boolean whatsappEnabled,

        boolean dailySummaryEnabled,
        @JsonFormat(pattern = "HH:mm") LocalTime dailySummaryTime,

        boolean weeklySummaryEnabled,
        DayOfWeek weeklySummaryDay,
        @JsonFormat(pattern = "HH:mm") LocalTime weeklySummaryTime,

        boolean budgetAlertEnabled,
        boolean importAlertEnabled,
        boolean securityAlertEnabled,

        String timezone,
        Instant serviceWindowOpenUntil,
        Instant lastTestMessageAt,
        long version
) {
    public static NotificationPreferenceResponse from(UserNotificationPreference preference, String maskedPhone) {
        return new NotificationPreferenceResponse(
                preference.getWhatsappPhoneCiphertext() != null,
                maskedPhone,
                preference.getWhatsappStatus(),
                preference.isWhatsappEnabled(),
                preference.isDailySummaryEnabled(),
                preference.getDailySummaryTime(),
                preference.isWeeklySummaryEnabled(),
                preference.getWeeklySummaryDay(),
                preference.getWeeklySummaryTime(),
                preference.isBudgetAlertEnabled(),
                preference.isImportAlertEnabled(),
                preference.isSecurityAlertEnabled(),
                preference.getTimezone(),
                preference.getServiceWindowExpiresAt(),
                preference.getLastTestMessageAt(),
                preference.getVersion()
        );
    }
}
