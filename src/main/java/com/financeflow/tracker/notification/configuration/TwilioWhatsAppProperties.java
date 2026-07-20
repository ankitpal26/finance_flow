package com.financeflow.tracker.notification.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "finance.notifications.whatsapp.twilio")
public record TwilioWhatsAppProperties(
        String accountSid,
        String authToken,
        String from,
        String publicBaseUrl,
        String sandboxJoinCode,
        ContentSids contentSids
) {
    public TwilioWhatsAppProperties {
        accountSid = safe(accountSid);
        authToken = safe(authToken);
        from = safe(from);
        publicBaseUrl = stripTrailingSlash(safe(publicBaseUrl));
        sandboxJoinCode = safe(sandboxJoinCode);
        contentSids = contentSids == null ? ContentSids.empty() : contentSids;
    }

    public String statusCallbackUrl() {
        return publicBaseUrl + "/api/v1/webhooks/twilio/whatsapp/status";
    }

    public String inboundWebhookUrl() {
        return publicBaseUrl + "/api/v1/webhooks/twilio/whatsapp/inbound";
    }

    private static String safe(String value) {
        return value == null ? "" : value.strip();
    }

    private static String stripTrailingSlash(String value) {
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    public record ContentSids(
            String test,
            String dailySummary,
            String weeklySummary,
            String budgetAlert,
            String importReview,
            String securityAlert
    ) {
        public ContentSids {
            test = safe(test);
            dailySummary = safe(dailySummary);
            weeklySummary = safe(weeklySummary);
            budgetAlert = safe(budgetAlert);
            importReview = safe(importReview);
            securityAlert = safe(securityAlert);
        }

        static ContentSids empty() {
            return new ContentSids("", "", "", "", "", "");
        }
    }
}
