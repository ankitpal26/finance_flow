package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.notification.configuration.WhatsAppNotificationProperties;
import com.financeflow.tracker.notification.domain.UserNotificationPreference;
import com.financeflow.tracker.notification.domain.UserNotificationPreferenceRepository;
import com.financeflow.tracker.notification.domain.WhatsAppPreferenceStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

@Component
public class DailySummaryScheduler {
    private final WhatsAppNotificationProperties properties;
    private final UserNotificationPreferenceRepository preferences;
    private final NotificationOutboxService outbox;

    public DailySummaryScheduler(WhatsAppNotificationProperties properties,
                                 UserNotificationPreferenceRepository preferences,
                                 NotificationOutboxService outbox) {
        this.properties = properties;
        this.preferences = preferences;
        this.outbox = outbox;
    }

    @Scheduled(cron = "${finance.notifications.whatsapp.scheduling.daily-scan-cron:0 */5 * * * *}", zone = "UTC")
    public void scan() {
        if (!properties.enabled()) return;
        for (UserNotificationPreference preference :
                preferences.findAllByWhatsappEnabledTrueAndWhatsappStatusAndDailySummaryEnabledTrue(
                        WhatsAppPreferenceStatus.ACTIVE)) {
            if (isDue(preference)) {
                outbox.enqueueDaily(preference, LocalDate.now(ZoneId.of(preference.getTimezone())));
            }
        }
    }

    private boolean isDue(UserNotificationPreference preference) {
        try {
            ZonedDateTime now = ZonedDateTime.now(ZoneId.of(preference.getTimezone()));
            LocalTime configured = preference.getDailySummaryTime();
            return configured != null && !now.toLocalTime().isBefore(configured);
        } catch (DateTimeException exception) {
            return false;
        }
    }
}
