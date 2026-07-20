package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.notification.infrastructure.PhoneNumberNormalizer;
import com.financeflow.tracker.notification.whatsapp.TwilioWebhookSignatureValidator;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.util.MultiValueMap;

import java.time.Instant;
import java.util.Locale;
import java.util.Set;

@Service
public class TwilioWhatsAppWebhookService {
    private static final Set<String> OPT_OUT = Set.of("STOP", "UNSUBSCRIBE", "CANCEL", "END", "QUIT");
    private final TwilioWebhookSignatureValidator signatureValidator;
    private final NotificationDeliveryService deliveries;
    private final NotificationPreferenceService preferences;
    private final NotificationMetrics metrics;

    public TwilioWhatsAppWebhookService(TwilioWebhookSignatureValidator signatureValidator,
                                        NotificationDeliveryService deliveries,
                                        NotificationPreferenceService preferences,
                                        NotificationMetrics metrics) {
        this.signatureValidator = signatureValidator;
        this.deliveries = deliveries;
        this.preferences = preferences;
        this.metrics = metrics;
    }

    public void validateSignature(HttpServletRequest request) {
        if (!signatureValidator.isValid(request)) {
            metrics.invalidWebhookSignature();
            throw ApiException.forbidden("WHATSAPP_SIGNATURE_INVALID", "Twilio webhook signature is invalid.");
        }
    }

    public void handleStatus(MultiValueMap<String, String> form) {
        String messageSid = first(form, "MessageSid");
        if (messageSid == null || messageSid.isBlank()) {
            throw ApiException.badRequest("MISSING_PARAMETER", "MessageSid is required.");
        }
        deliveries.applyTwilioStatus(
                messageSid,
                first(form, "MessageStatus"),
                first(form, "ErrorCode"),
                first(form, "ErrorMessage")
        );
    }

    public void handleInbound(MultiValueMap<String, String> form) {
        String from = first(form, "From");
        if (from == null || !from.startsWith("whatsapp:")) {
            throw ApiException.badRequest("WHATSAPP_INVALID_PHONE", "Inbound From must be a WhatsApp E.164 address.");
        }
        String e164 = PhoneNumberNormalizer.normalizeE164(from.substring("whatsapp:".length()));
        String body = first(form, "Body");
        String normalizedBody = body == null ? "" : body.strip().toUpperCase(Locale.ROOT);
        if (OPT_OUT.contains(normalizedBody)) {
            preferences.inboundOptOut(e164);
        } else {
            preferences.openServiceWindow(e164, Instant.now());
        }
    }

    private String first(MultiValueMap<String, String> form, String key) {
        String value = form.getFirst(key);
        return value == null ? null : value.strip();
    }
}
