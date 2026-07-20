package com.financeflow.tracker.notification.whatsapp;

import java.time.Instant;

public record WhatsAppSendResult(
        String provider,
        String providerMessageId,
        String providerStatus,
        Instant acceptedAt
) {}
