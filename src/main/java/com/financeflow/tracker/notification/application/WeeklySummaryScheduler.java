package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.notification.configuration.WhatsAppNotificationProperties;
import com.financeflow.tracker.notification.domain.UserNotificationPreference;
import com.financeflow.tracker.notification.domain.UserNotificationPreferenceRepository;
import com.financeflow.tracker.notification.domain.WhatsAppPreferenceStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

@Component
public class WeeklySummaryScheduler {
    private final WhatsAppNotificationProperties properties;
    private final UserNotificationPreferenceRepository preferences;
    private final NotificationOutboxService outbox;

    public WeeklySummaryScheduler(WhatsAppNotificationProperties properties,
                                  UserNotificationPreferenceRepository preferences,
                                  NotificationOutboxService outbox) {
        this.properties = properties;
        this.preferences = preferences;
        this.outbox = outbox;
    }

    @Scheduled(cron = "${finance.notifications.whatsapp.scheduling.weekly-scan-cron:0 */15 * * * *}", zone = "UTC")
    public void scan() {
        if (!properties.enabled()) return;
        for (UserNotificationPreference preference :
                preferences.findAllByWhatsappEnabledTrueAndWhatsappStatusAndWeeklySummaryEnabledTrue(
                        WhatsAppPreferenceStatus.ACTIVE)) {
            dueWeekStart(preference).ifPresent(weekStart -> outbox.enqueueWeekly(preference, weekStart));
        }
    }

    private java.util.Optional<LocalDate> dueWeekStart(UserNotificationPreference preference) {
        try {
            ZonedDateTime now = ZonedDateTime.now(ZoneId.of(preference.getTimezone()));
            if (preference.getWeeklySummaryDay() == null || preference.getWeeklySummaryTime() == null) {
                return java.util.Optional.empty();
            }
            if (now.getDayOfWeek() != preference.getWeeklySummaryDay()) {
                return java.util.Optional.empty();
            }
            if (now.toLocalTime().isBefore(preference.getWeeklySummaryTime())) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
        } catch (DateTimeException exception) {
            return java.util.Optional.empty();
        }
    }
}
