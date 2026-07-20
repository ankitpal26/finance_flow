package com.financeflow.tracker.notification.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;

public record WhatsAppOptInRequest(
        @NotBlank @Size(max = 30) String phoneNumber,
        boolean consentAccepted,
        @NotBlank @Size(max = 50) String consentTextVersion,
        boolean dailySummaryEnabled,
        @NotNull @JsonFormat(pattern = "HH:mm") LocalTime dailySummaryTime,
        @NotBlank @Size(max = 50) String timezone
) {}
