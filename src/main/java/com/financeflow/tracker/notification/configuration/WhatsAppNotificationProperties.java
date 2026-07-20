package com.financeflow.tracker.notification.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "finance.notifications.whatsapp")
public record WhatsAppNotificationProperties(
        boolean enabled,
        WhatsAppProviderType provider,
        boolean sandbox,
        boolean allowFreeformInServiceWindow
) {
    public WhatsAppNotificationProperties {
        if (provider == null) provider = WhatsAppProviderType.TWILIO;
    }
}
