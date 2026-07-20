package com.financeflow.tracker.notification.api.dto;

public record NotificationCapabilityResponse(
        boolean whatsappAvailable,
        String provider,
        boolean sandbox,
        String sandboxFromMasked,
        String sandboxJoinCode,
        int serviceWindowHours
) {}
