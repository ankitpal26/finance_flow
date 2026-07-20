package com.financeflow.tracker.notification.configuration;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "finance.notifications.whatsapp.retry")
public record NotificationRetryProperties(
        @Min(1) int maxAttempts,
        @Min(1) long initialDelaySeconds
) {
    public NotificationRetryProperties {
        if (maxAttempts == 0) maxAttempts = 5;
        if (initialDelaySeconds == 0) initialDelaySeconds = 60;
    }
}
