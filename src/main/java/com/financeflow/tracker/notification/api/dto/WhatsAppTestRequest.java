package com.financeflow.tracker.notification.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WhatsAppTestRequest(
        @NotBlank @Size(max = 100) String idempotencyKey
) {}
