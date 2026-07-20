package com.financeflow.tracker.notification.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "finance.notifications.whatsapp.scheduling")
public record NotificationSchedulerProperties(
        String dailyScanCron,
        String weeklyScanCron
) {
    public NotificationSchedulerProperties {
        dailyScanCron = dailyScanCron == null || dailyScanCron.isBlank() ? "0 */5 * * * *" : dailyScanCron.strip();
        weeklyScanCron = weeklyScanCron == null || weeklyScanCron.isBlank() ? "0 */15 * * * *" : weeklyScanCron.strip();
    }
}
