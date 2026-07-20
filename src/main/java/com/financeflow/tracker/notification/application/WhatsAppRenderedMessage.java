package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.notification.whatsapp.WhatsAppTemplateKey;

import java.util.Map;

public record WhatsAppRenderedMessage(
        WhatsAppTemplateKey templateKey,
        String freeformBody,
        Map<String, String> templateVariables
) {
    public WhatsAppRenderedMessage {
        templateVariables = templateVariables == null ? Map.of() : Map.copyOf(templateVariables);
    }
}
