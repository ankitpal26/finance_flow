package com.financeflow.tracker.notification.api.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record NotificationPreferenceUpdateRequest(
        boolean whatsappEnabled,
        boolean dailySummaryEnabled,
        @NotNull @JsonFormat(pattern = "HH:mm") LocalTime dailySummaryTime,
        boolean weeklySummaryEnabled,
        @NotNull DayOfWeek weeklySummaryDay,
        @NotNull @JsonFormat(pattern = "HH:mm") LocalTime weeklySummaryTime,
        boolean budgetAlertEnabled,
        boolean importAlertEnabled,
        boolean securityAlertEnabled,
        @NotBlank @Size(max = 50) String timezone,
        @NotNull Long version
) {}
