package com.financeflow.tracker.expense.api;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.category.domain.ExpenseCategory;
import com.financeflow.tracker.expense.domain.Expense;
import com.financeflow.tracker.expense.domain.ExpenseSource;
import com.financeflow.tracker.payment.domain.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ExpenseDtos {
    private ExpenseDtos() {}

    public record CreateExpenseRequest(
            @NotNull LocalDate expenseDate,
            @NotBlank @Size(max = 200) String description,
            @NotNull UUID categoryId,
            @NotNull UUID paymentMethodId,
            @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 17, fraction = 2) BigDecimal amount,
            @Size(max = 2000) String notes
    ) {}

    public record UpdateExpenseRequest(
            @NotNull LocalDate expenseDate,
            @NotBlank @Size(max = 200) String description,
            @NotNull UUID categoryId,
            @NotNull UUID paymentMethodId,
            @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 17, fraction = 2) BigDecimal amount,
            @Size(max = 2000) String notes,
            @NotNull Long version
    ) {}

    public record BulkExpenseRequest(
            @NotNull @Size(min = 1, max = 100) List<@Valid CreateExpenseRequest> expenses
    ) {}

    public record Lookup(UUID id, String name) {}

    public record CategoryLookup(UUID id, String name, BudgetBucket budgetBucket, String color) {}

    public record ExpenseResponse(
            UUID id,
            LocalDate expenseDate,
            String description,
            CategoryLookup category,
            BigDecimal amount,
            String currencyCode,
            Lookup paymentMethod,
            BudgetBucket budgetBucket,
            String notes,
            ExpenseSource source,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static ExpenseResponse from(Expense expense, ExpenseCategory category, PaymentMethod paymentMethod) {
            return new ExpenseResponse(
                    expense.getId(), expense.getExpenseDate(), expense.getDescription(),
                    new CategoryLookup(category.getId(), category.getName(), expense.getBucketSnapshot(), category.getColor()),
                    expense.getAmount(), expense.getCurrencyCode(),
                    new Lookup(paymentMethod.getId(), paymentMethod.getName()), expense.getBucketSnapshot(),
                    expense.getNotes(), expense.getSource(), expense.getVersion(),
                    expense.getCreatedAt(), expense.getUpdatedAt()
            );
        }
    }
}
