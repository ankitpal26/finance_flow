package com.financeflow.tracker.notification.whatsapp;

public interface WhatsAppNotificationProvider {
    WhatsAppSendResult send(WhatsAppSendCommand command);
}
