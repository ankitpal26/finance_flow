package com.financeflow.tracker.expense.domain;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "expense")
public class Expense extends BaseEntity {
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @Column(name = "payment_method_id", nullable = false)
    private UUID paymentMethodId;

    @Enumerated(EnumType.STRING)
    @Column(name = "bucket_snapshot", nullable = false, length = 16)
    private BudgetBucket bucketSnapshot;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Column(length = 2000)
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExpenseSource source;

    @Column(name = "client_request_id", length = 100)
    private String clientRequestId;

    @Column(name = "source_transaction_id")
    private UUID sourceTransactionId;

    @Column(name = "auto_categorized", nullable = false)
    private boolean autoCategorized;

    @Column(name = "category_confidence", precision = 5, scale = 4)
    private BigDecimal categoryConfidence;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Expense() {}

    public static Expense create(UUID userId, LocalDate date, String description,
                                 UUID categoryId, UUID paymentMethodId, BudgetBucket bucket,
                                 BigDecimal amount, String currencyCode, String notes,
                                 ExpenseSource source, String clientRequestId) {
        Expense expense = new Expense();
        expense.userId = userId;
        expense.clientRequestId = clientRequestId;
        expense.source = source;
        expense.currencyCode = currencyCode;
        expense.update(date, description, categoryId, paymentMethodId, bucket, amount, notes);
        return expense;
    }

    public static Expense createImported(UUID userId, LocalDate date, String description,
                                         UUID categoryId, UUID paymentMethodId, BudgetBucket bucket,
                                         BigDecimal amount, String currencyCode, String notes,
                                         UUID sourceTransactionId, boolean autoCategorized,
                                         BigDecimal categoryConfidence) {
        Expense expense = create(userId, date, description, categoryId, paymentMethodId, bucket,
                amount, currencyCode, notes, ExpenseSource.BANK_STATEMENT, null);
        expense.sourceTransactionId = sourceTransactionId;
        expense.autoCategorized = autoCategorized;
        expense.categoryConfidence = categoryConfidence;
        return expense;
    }

    public void update(LocalDate date, String description, UUID categoryId, UUID paymentMethodId,
                       BudgetBucket bucket, BigDecimal amount, String notes) {
        this.expenseDate = date;
        this.description = description.strip();
        this.categoryId = categoryId;
        this.paymentMethodId = paymentMethodId;
        this.bucketSnapshot = bucket;
        this.amount = amount;
        this.notes = notes == null || notes.isBlank() ? null : notes.strip();
    }

    public void softDelete() { this.deletedAt = Instant.now(); }

    public UUID getUserId() { return userId; }
    public LocalDate getExpenseDate() { return expenseDate; }
    public String getDescription() { return description; }
    public UUID getCategoryId() { return categoryId; }
    public UUID getPaymentMethodId() { return paymentMethodId; }
    public BudgetBucket getBucketSnapshot() { return bucketSnapshot; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrencyCode() { return currencyCode; }
    public String getNotes() { return notes; }
    public ExpenseSource getSource() { return source; }
    public String getClientRequestId() { return clientRequestId; }
    public UUID getSourceTransactionId() { return sourceTransactionId; }
    public boolean isAutoCategorized() { return autoCategorized; }
    public BigDecimal getCategoryConfidence() { return categoryConfidence; }
    public Instant getDeletedAt() { return deletedAt; }
}
