package com.financeflow.tracker.notification.configuration;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

import java.util.Base64;

@Component
public class WhatsAppConfigurationValidator implements InitializingBean {
    private final WhatsAppNotificationProperties whatsapp;
    private final TwilioWhatsAppProperties twilio;
    private final PhoneEncryptionProperties encryption;

    public WhatsAppConfigurationValidator(WhatsAppNotificationProperties whatsapp,
                                          TwilioWhatsAppProperties twilio,
                                          PhoneEncryptionProperties encryption) {
        this.whatsapp = whatsapp;
        this.twilio = twilio;
        this.encryption = encryption;
    }

    @Override
    public void afterPropertiesSet() {
        if (!whatsapp.enabled()) {
            return;
        }
        if (whatsapp.provider() != WhatsAppProviderType.TWILIO) {
            throw new IllegalStateException("Unsupported WhatsApp provider configuration.");
        }
        require(twilio.accountSid(), "TWILIO_ACCOUNT_SID is required when WhatsApp is enabled.");
        require(twilio.authToken(), "TWILIO_AUTH_TOKEN is required when WhatsApp is enabled.");
        require(twilio.from(), "TWILIO_WHATSAPP_FROM is required when WhatsApp is enabled.");
        require(twilio.publicBaseUrl(), "FINANCE_PUBLIC_BASE_URL is required when WhatsApp is enabled.");
        if (!twilio.from().startsWith("whatsapp:+")) {
            throw new IllegalStateException("TWILIO_WHATSAPP_FROM must use the whatsapp:+ E.164 format.");
        }
        validateAesKey(encryption.phoneEncryptionKey());
        require(encryption.phoneLookupHmacKey(), "FINANCE_PHONE_LOOKUP_HMAC_KEY is required when WhatsApp is enabled.");
    }

    private void require(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(message);
        }
    }

    private void validateAesKey(String value) {
        require(value, "FINANCE_PHONE_ENCRYPTION_KEY is required when WhatsApp is enabled.");
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("FINANCE_PHONE_ENCRYPTION_KEY must be base64 encoded.");
        }
        if (decoded.length != 32) {
            throw new IllegalStateException("FINANCE_PHONE_ENCRYPTION_KEY must decode to 32 bytes.");
        }
    }
}
