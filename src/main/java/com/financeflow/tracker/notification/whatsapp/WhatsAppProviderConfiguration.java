package com.financeflow.tracker.notification.whatsapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.financeflow.tracker.notification.configuration.TwilioWhatsAppProperties;
import com.financeflow.tracker.notification.configuration.WhatsAppNotificationProperties;
import com.financeflow.tracker.notification.configuration.WhatsAppProviderType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class WhatsAppProviderConfiguration {
    @Bean
    WhatsAppNotificationProvider whatsAppNotificationProvider(WhatsAppNotificationProperties whatsapp,
                                                              TwilioWhatsAppProperties twilio,
                                                              ObjectMapper objectMapper) {
        if (!whatsapp.enabled()) {
            return new DisabledWhatsAppNotificationProvider();
        }
        if (whatsapp.provider() == WhatsAppProviderType.TWILIO) {
            return new TwilioWhatsAppNotificationProvider(twilio, objectMapper);
        }
        return new DisabledWhatsAppNotificationProvider();
    }
}
