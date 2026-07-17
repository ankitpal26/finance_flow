package com.financeflow.tracker.auth.application;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordPolicyTest {
    @Test
    void acceptsStrongPassword() {
        assertThatCode(() -> PasswordPolicy.validate("ExpenseFlow9!"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsShortOrIncompletePassword() {
        assertThatThrownBy(() -> PasswordPolicy.validate("password1234"))
                .hasMessageContaining("uppercase, lowercase, number, and symbol");
        assertThatThrownBy(() -> PasswordPolicy.validate("Short1!"))
                .hasMessageContaining("between 12 and 128");
    }
}
