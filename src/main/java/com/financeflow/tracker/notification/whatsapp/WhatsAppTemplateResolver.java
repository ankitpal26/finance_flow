package com.financeflow.tracker.notification.whatsapp;

import com.financeflow.tracker.notification.configuration.TwilioWhatsAppProperties;
import com.financeflow.tracker.notification.domain.NotificationType;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class WhatsAppTemplateResolver {
    private final TwilioWhatsAppProperties properties;

    public WhatsAppTemplateResolver(TwilioWhatsAppProperties properties) {
        this.properties = properties;
    }

    public WhatsAppTemplateKey templateKey(NotificationType type) {
        return switch (type) {
            case TEST_WHATSAPP -> WhatsAppTemplateKey.TEST;
            case DAILY_EXPENSE_SUMMARY -> WhatsAppTemplateKey.DAILY_SUMMARY;
            case WEEKLY_EXPENSE_SUMMARY -> WhatsAppTemplateKey.WEEKLY_SUMMARY;
            case BUDGET_THRESHOLD_ALERT -> WhatsAppTemplateKey.BUDGET_ALERT;
            case IMPORT_REVIEW_READY -> WhatsAppTemplateKey.IMPORT_REVIEW;
            case SECURITY_LOGIN_ALERT, PASSWORD_CHANGED_ALERT -> WhatsAppTemplateKey.SECURITY_ALERT;
        };
    }

    public Optional<String> contentSid(NotificationType type) {
        TwilioWhatsAppProperties.ContentSids content = properties.contentSids();
        String sid = switch (type) {
            case TEST_WHATSAPP -> content.test();
            case DAILY_EXPENSE_SUMMARY -> content.dailySummary();
            case WEEKLY_EXPENSE_SUMMARY -> content.weeklySummary();
            case BUDGET_THRESHOLD_ALERT -> content.budgetAlert();
            case IMPORT_REVIEW_READY -> content.importReview();
            case SECURITY_LOGIN_ALERT, PASSWORD_CHANGED_ALERT -> content.securityAlert();
        };
        return sid == null || sid.isBlank() ? Optional.empty() : Optional.of(sid);
    }
}
