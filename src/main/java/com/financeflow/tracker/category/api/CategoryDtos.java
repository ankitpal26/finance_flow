package com.financeflow.tracker.category.api;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.category.domain.ExpenseCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class CategoryDtos {
    private CategoryDtos() {}

    public record CategoryRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull BudgetBucket budgetBucket,
            @NotBlank @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "must be a six-digit hex color") String color,
            @Size(max = 60) String icon,
            @Min(0) @Max(10000) int sortOrder,
            Boolean active
    ) {}

    public record CategoryResponse(
            UUID id,
            String name,
            BudgetBucket budgetBucket,
            String color,
            String icon,
            int sortOrder,
            boolean active,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static CategoryResponse from(ExpenseCategory category) {
            return new CategoryResponse(
                    category.getId(), category.getName(), category.getBudgetBucket(), category.getColor(),
                    category.getIcon(), category.getSortOrder(), category.isActive(), category.getVersion(),
                    category.getCreatedAt(), category.getUpdatedAt()
            );
        }
    }
}
