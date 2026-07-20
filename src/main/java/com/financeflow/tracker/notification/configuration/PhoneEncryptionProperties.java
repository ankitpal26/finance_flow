package com.financeflow.tracker.notification.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "finance.notifications.encryption")
public record PhoneEncryptionProperties(
        String phoneEncryptionKey,
        String phoneLookupHmacKey
) {
    public PhoneEncryptionProperties {
        phoneEncryptionKey = phoneEncryptionKey == null ? "" : phoneEncryptionKey.strip();
        phoneLookupHmacKey = phoneLookupHmacKey == null ? "" : phoneLookupHmacKey.strip();
    }
}
