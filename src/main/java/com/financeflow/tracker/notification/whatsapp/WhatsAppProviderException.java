package com.financeflow.tracker.notification.whatsapp;

public class WhatsAppProviderException extends RuntimeException {
    private final String errorCode;
    private final boolean retryable;

    public WhatsAppProviderException(String errorCode, String message, boolean retryable) {
        super(message);
        this.errorCode = errorCode;
        this.retryable = retryable;
    }

    public WhatsAppProviderException(String errorCode, String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.retryable = retryable;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
