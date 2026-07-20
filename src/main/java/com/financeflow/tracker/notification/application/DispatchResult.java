package com.financeflow.tracker.notification.application;

import java.time.Instant;

public record DispatchResult(
        boolean success,
        boolean retryable,
        String errorCode,
        String errorMessage,
        Instant nextAttemptAt
) {
    public static DispatchResult successful() {
        return new DispatchResult(true, false, null, null, null);
    }

    public static DispatchResult retry(String code, String message, Instant nextAttemptAt) {
        return new DispatchResult(false, true, code, message, nextAttemptAt);
    }

    public static DispatchResult failed(String code, String message) {
        return new DispatchResult(false, false, code, message, null);
    }
}
