package com.financeflow.tracker.auth.application;

import com.financeflow.tracker.common.error.ApiException;

public final class PasswordPolicy {
    private PasswordPolicy() {}

    public static void validate(String password) {
        if (password == null || password.length() < 12 || password.length() > 128) {
            throw ApiException.badRequest("WEAK_PASSWORD", "Password must be between 12 and 128 characters.");
        }
        boolean upper = false;
        boolean lower = false;
        boolean digit = false;
        boolean symbol = false;
        for (char character : password.toCharArray()) {
            if (Character.isUpperCase(character)) upper = true;
            else if (Character.isLowerCase(character)) lower = true;
            else if (Character.isDigit(character)) digit = true;
            else if (!Character.isWhitespace(character)) symbol = true;
        }
        if (!(upper && lower && digit && symbol)) {
            throw ApiException.badRequest("WEAK_PASSWORD",
                    "Password must include uppercase, lowercase, number, and symbol characters.");
        }
    }
}
