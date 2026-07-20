package com.financeflow.tracker.notification.whatsapp;

public class DisabledWhatsAppNotificationProvider implements WhatsAppNotificationProvider {
    @Override
    public WhatsAppSendResult send(WhatsAppSendCommand command) {
        throw new WhatsAppProviderException("WHATSAPP_DISABLED", "WhatsApp notifications are disabled.", false);
    }
}
