package com.financeflow.tracker.expense.domain;

import com.financeflow.tracker.category.domain.BudgetBucket;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.UUID;

public final class ExpenseSpecifications {
    private ExpenseSpecifications() {}

    public static Specification<Expense> visibleTo(UUID userId) {
        return (root, query, cb) -> cb.and(
                cb.equal(root.get("userId"), userId),
                cb.isNull(root.get("deletedAt"))
        );
    }

    public static Specification<Expense> from(LocalDate value) {
        return value == null ? null : (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("expenseDate"), value);
    }

    public static Specification<Expense> toExclusive(LocalDate value) {
        return value == null ? null : (root, query, cb) -> cb.lessThan(root.get("expenseDate"), value);
    }

    public static Specification<Expense> category(UUID value) {
        return value == null ? null : (root, query, cb) -> cb.equal(root.get("categoryId"), value);
    }

    public static Specification<Expense> paymentMethod(UUID value) {
        return value == null ? null : (root, query, cb) -> cb.equal(root.get("paymentMethodId"), value);
    }

    public static Specification<Expense> bucket(BudgetBucket value) {
        return value == null ? null : (root, query, cb) -> cb.equal(root.get("bucketSnapshot"), value);
    }

    public static Specification<Expense> search(String value) {
        if (value == null || value.isBlank()) return null;
        String pattern = "%" + value.strip().toLowerCase() + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("description")), pattern),
                cb.like(cb.lower(cb.coalesce(root.get("notes"), "")), pattern)
        );
    }
}
