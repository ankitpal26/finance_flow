package com.financeflow.tracker.notification.whatsapp;

import java.util.Map;

public record WhatsAppSendCommand(
        String recipientE164,
        WhatsAppSendMode sendMode,
        WhatsAppTemplateKey templateKey,
        String contentSid,
        Map<String, String> templateVariables,
        String freeformBody,
        String statusCallbackUrl,
        String idempotencyKey
) {
    public WhatsAppSendCommand {
        templateVariables = templateVariables == null ? Map.of() : Map.copyOf(templateVariables);
    }
}
