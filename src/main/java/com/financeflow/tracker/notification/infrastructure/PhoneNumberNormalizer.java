package com.financeflow.tracker.notification.infrastructure;

import com.financeflow.tracker.common.error.ApiException;

import java.util.regex.Pattern;

public final class PhoneNumberNormalizer {
    private static final Pattern E164 = Pattern.compile("^\\+[1-9]\\d{7,14}$");

    private PhoneNumberNormalizer() {}

    public static String normalizeE164(String input) {
        if (input == null || input.isBlank()) {
            throw invalid();
        }
        String normalized = input.replace(" ", "")
                .replace("-", "")
                .replace("(", "")
                .replace(")", "")
                .strip();
        if (!E164.matcher(normalized).matches()) {
            throw invalid();
        }
        return normalized;
    }

    public static String toTwilioWhatsAppAddress(String e164) {
        return "whatsapp:" + normalizeE164(e164);
    }

    public static String last4(String e164) {
        String normalized = normalizeE164(e164);
        return normalized.substring(normalized.length() - 4);
    }

    public static String mask(String e164) {
        String normalized = normalizeE164(e164);
        String prefix;
        if (normalized.startsWith("+91") && normalized.length() == 13) {
            prefix = "+91";
        } else if (normalized.startsWith("+1") && normalized.length() == 12) {
            prefix = "+1";
        } else {
            prefix = normalized.substring(0, Math.min(3, normalized.length() - 4));
        }
        return prefix + "******" + normalized.substring(normalized.length() - 4);
    }

    public static String maskTwilioAddress(String twilioAddress) {
        if (twilioAddress == null || !twilioAddress.startsWith("whatsapp:")) {
            return null;
        }
        return mask(twilioAddress.substring("whatsapp:".length()));
    }

    private static ApiException invalid() {
        return ApiException.badRequest("WHATSAPP_INVALID_PHONE", "Phone number must be a valid E.164 value.");
    }
}
