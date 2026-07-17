package com.financeflow.tracker.user.api;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.financial.api.FinancialDtos.FinancialSettingsResponse;
import com.financeflow.tracker.payment.domain.PaymentMethodType;
import com.financeflow.tracker.user.domain.AppUser;
import com.financeflow.tracker.user.domain.UserRole;
import com.financeflow.tracker.user.domain.UserStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class UserDtos {
    private UserDtos() {}

    public record ProfileResponse(
            UUID id,
            String email,
            String displayName,
            UserStatus status,
            Instant emailVerifiedAt,
            Set<UserRole> roles,
            Instant createdAt,
            Instant updatedAt,
            long version
    ) {
        public static ProfileResponse from(AppUser user) {
            return new ProfileResponse(
                    user.getId(), user.getEmail(), user.getDisplayName(), user.getStatus(),
                    user.getEmailVerifiedAt(), user.getRoles(), user.getCreatedAt(), user.getUpdatedAt(), user.getVersion());
        }
    }

    public record UpdateProfileRequest(@NotBlank @Size(min = 2, max = 120) String displayName) {}
    public record DeleteAccountRequest(@NotBlank @Size(max = 128) String password) {}

    public record ExportCategory(UUID id, String name, BudgetBucket budgetBucket, String color, boolean active) {}
    public record ExportPaymentMethod(UUID id, String name, PaymentMethodType methodType, boolean active) {}
    public record ExportExpense(
            UUID id, LocalDate expenseDate, String description, UUID categoryId, UUID paymentMethodId,
            BudgetBucket budgetBucket, BigDecimal amount, String currencyCode, String notes, Instant createdAt
    ) {}

    public record AccountExport(
            Instant exportedAt,
            ProfileResponse profile,
            FinancialSettingsResponse financialSettings,
            List<ExportCategory> categories,
            List<ExportPaymentMethod> paymentMethods,
            List<ExportExpense> expenses
    ) {}
}
