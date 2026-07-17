package com.financeflow.tracker.category.domain;

import com.financeflow.tracker.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "expense_category")
public class ExpenseCategory extends BaseEntity {
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "budget_bucket", nullable = false, length = 16)
    private BudgetBucket budgetBucket;

    @Column(nullable = false, length = 16)
    private String color;

    @Column(length = 60)
    private String icon;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active;

    protected ExpenseCategory() {}

    public static ExpenseCategory create(UUID userId, String name, BudgetBucket bucket,
                                         String color, String icon, int sortOrder) {
        ExpenseCategory category = new ExpenseCategory();
        category.userId = userId;
        category.name = name.strip();
        category.budgetBucket = bucket;
        category.color = color;
        category.icon = icon == null || icon.isBlank() ? null : icon.strip();
        category.sortOrder = sortOrder;
        category.active = true;
        return category;
    }

    public UUID getUserId() { return userId; }
    public String getName() { return name; }
    public BudgetBucket getBudgetBucket() { return budgetBucket; }
    public String getColor() { return color; }
    public String getIcon() { return icon; }
    public int getSortOrder() { return sortOrder; }
    public boolean isActive() { return active; }

    public void update(String name, BudgetBucket bucket, String color, String icon, int sortOrder, boolean active) {
        this.name = name.strip();
        this.budgetBucket = bucket;
        this.color = color;
        this.icon = icon == null || icon.isBlank() ? null : icon.strip();
        this.sortOrder = sortOrder;
        this.active = active;
    }

    public void deactivate() { this.active = false; }
}
