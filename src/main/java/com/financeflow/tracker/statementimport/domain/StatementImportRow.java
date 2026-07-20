package com.financeflow.tracker.statementimport.domain;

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
@Table(name = "statement_import_row")
public class StatementImportRow extends BaseEntity {
    @Column(name = "import_batch_id", nullable = false, updatable = false)
    private UUID importBatchId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "`row_number`", nullable = false, updatable = false)
    private int rowNumber;

    @Column(name = "transaction_date", nullable = false, updatable = false)
    private LocalDate transactionDate;

    @Column(name = "transaction_timestamp", updatable = false)
    private Instant transactionTimestamp;

    @Column(name = "value_date", updatable = false)
    private LocalDate valueDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private TransactionDirection direction;

    @Column(nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "currency_code", nullable = false, length = 3, updatable = false, columnDefinition = "char(3)")
    private String currencyCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_channel", length = 30)
    private PaymentChannel paymentChannel;

    @Column(length = 1000)
    private String narration;

    @Column(name = "reference_number", length = 200, updatable = false)
    private String referenceNumber;

    @Column(name = "merchant_name", length = 250)
    private String merchantName;

    @Column(name = "counterparty_vpa", length = 250)
    private String counterpartyVpa;

    @Column(name = "balance_after_transaction", precision = 19, scale = 2, updatable = false)
    private BigDecimal balanceAfterTransaction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TransactionClassification classification;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 30)
    private ImportRowStatus reviewStatus;

    @Column(name = "include_in_commit", nullable = false)
    private boolean includeInCommit;

    @Column(name = "suggested_category_id")
    private UUID suggestedCategoryId;

    @Column(name = "confirmed_category_id")
    private UUID confirmedCategoryId;

    @Column(name = "suggested_payment_method_id")
    private UUID suggestedPaymentMethodId;

    @Column(name = "confirmed_payment_method_id")
    private UUID confirmedPaymentMethodId;

    @Column(name = "confidence_score", precision = 5, scale = 4)
    private BigDecimal confidenceScore;

    @Column(name = "deduplication_hash", nullable = false, length = 64, updatable = false, columnDefinition = "char(64)")
    private String deduplicationHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "deduplication_strength", nullable = false, length = 20, updatable = false)
    private DeduplicationStrength deduplicationStrength;

    @Column(name = "duplicate_transaction_id")
    private UUID duplicateTransactionId;

    @Column(name = "validation_error", length = 1000)
    private String validationError;

    @Column(name = "remember_merchant_rule", nullable = false)
    private boolean rememberMerchantRule;

    protected StatementImportRow() {}

    public static StatementImportRow create(UUID batchId, UUID userId, int rowNumber,
                                            LocalDate transactionDate, Instant transactionTimestamp,
                                            LocalDate valueDate, TransactionDirection direction,
                                            BigDecimal amount, String currencyCode, PaymentChannel paymentChannel,
                                            String narration, String referenceNumber, String merchantName,
                                            String counterpartyVpa, BigDecimal balanceAfterTransaction,
                                            TransactionClassification classification, ImportRowStatus reviewStatus,
                                            boolean includeInCommit, UUID suggestedCategoryId,
                                            UUID confirmedCategoryId, UUID suggestedPaymentMethodId,
                                            UUID confirmedPaymentMethodId, BigDecimal confidenceScore,
                                            String deduplicationHash, DeduplicationStrength deduplicationStrength,
                                            UUID duplicateTransactionId, String validationError) {
        StatementImportRow row = new StatementImportRow();
        row.importBatchId = batchId;
        row.userId = userId;
        row.rowNumber = rowNumber;
        row.transactionDate = transactionDate;
        row.transactionTimestamp = transactionTimestamp;
        row.valueDate = valueDate;
        row.direction = direction;
        row.amount = amount;
        row.currencyCode = currencyCode;
        row.paymentChannel = paymentChannel;
        row.narration = blankToNull(narration);
        row.referenceNumber = blankToNull(referenceNumber);
        row.merchantName = blankToNull(merchantName);
        row.counterpartyVpa = blankToNull(counterpartyVpa);
        row.balanceAfterTransaction = balanceAfterTransaction;
        row.classification = classification;
        row.reviewStatus = reviewStatus;
        row.includeInCommit = includeInCommit;
        row.suggestedCategoryId = suggestedCategoryId;
        row.confirmedCategoryId = confirmedCategoryId;
        row.suggestedPaymentMethodId = suggestedPaymentMethodId;
        row.confirmedPaymentMethodId = confirmedPaymentMethodId;
        row.confidenceScore = confidenceScore;
        row.deduplicationHash = deduplicationHash;
        row.deduplicationStrength = deduplicationStrength;
        row.duplicateTransactionId = duplicateTransactionId;
        row.validationError = blankToNull(validationError);
        return row;
    }

    public void updateReview(Boolean includeInCommit, TransactionClassification classification,
                             UUID confirmedCategoryId, UUID confirmedPaymentMethodId,
                             String merchantName, PaymentChannel paymentChannel, Boolean rememberMerchantRule) {
        if (includeInCommit != null) this.includeInCommit = includeInCommit;
        if (classification != null) this.classification = classification;
        if (confirmedCategoryId != null) this.confirmedCategoryId = confirmedCategoryId;
        if (confirmedPaymentMethodId != null) this.confirmedPaymentMethodId = confirmedPaymentMethodId;
        if (merchantName != null) this.merchantName = blankToNull(merchantName);
        if (paymentChannel != null) this.paymentChannel = paymentChannel;
        if (rememberMerchantRule != null) this.rememberMerchantRule = rememberMerchantRule;
        refreshReviewStatus();
    }

    public void refreshReviewStatus() {
        if (reviewStatus == ImportRowStatus.INVALID || reviewStatus == ImportRowStatus.DUPLICATE
                || reviewStatus == ImportRowStatus.COMMITTED) {
            if (!includeInCommit && reviewStatus != ImportRowStatus.COMMITTED) {
                reviewStatus = ImportRowStatus.IGNORED;
            }
            return;
        }
        if (!includeInCommit) {
            reviewStatus = ImportRowStatus.IGNORED;
        } else if (classification == TransactionClassification.EXPENSE
                && (confirmedCategoryId == null || confirmedPaymentMethodId == null)) {
            reviewStatus = ImportRowStatus.NEEDS_REVIEW;
        } else {
            reviewStatus = ImportRowStatus.CONFIRMED;
        }
    }

    public void markDuplicate(UUID duplicateTransactionId) {
        this.duplicateTransactionId = duplicateTransactionId;
        this.includeInCommit = false;
        this.reviewStatus = ImportRowStatus.DUPLICATE;
    }

    public void markCommitted() {
        this.reviewStatus = ImportRowStatus.COMMITTED;
        this.includeInCommit = false;
    }

    public UUID getImportBatchId() { return importBatchId; }
    public UUID getUserId() { return userId; }
    public int getRowNumber() { return rowNumber; }
    public LocalDate getTransactionDate() { return transactionDate; }
    public Instant getTransactionTimestamp() { return transactionTimestamp; }
    public LocalDate getValueDate() { return valueDate; }
    public TransactionDirection getDirection() { return direction; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrencyCode() { return currencyCode; }
    public PaymentChannel getPaymentChannel() { return paymentChannel; }
    public String getNarration() { return narration; }
    public String getReferenceNumber() { return referenceNumber; }
    public String getMerchantName() { return merchantName; }
    public String getCounterpartyVpa() { return counterpartyVpa; }
    public BigDecimal getBalanceAfterTransaction() { return balanceAfterTransaction; }
    public TransactionClassification getClassification() { return classification; }
    public ImportRowStatus getReviewStatus() { return reviewStatus; }
    public boolean isIncludeInCommit() { return includeInCommit; }
    public UUID getSuggestedCategoryId() { return suggestedCategoryId; }
    public UUID getConfirmedCategoryId() { return confirmedCategoryId; }
    public UUID getSuggestedPaymentMethodId() { return suggestedPaymentMethodId; }
    public UUID getConfirmedPaymentMethodId() { return confirmedPaymentMethodId; }
    public BigDecimal getConfidenceScore() { return confidenceScore; }
    public String getDeduplicationHash() { return deduplicationHash; }
    public DeduplicationStrength getDeduplicationStrength() { return deduplicationStrength; }
    public UUID getDuplicateTransactionId() { return duplicateTransactionId; }
    public String getValidationError() { return validationError; }
    public boolean isRememberMerchantRule() { return rememberMerchantRule; }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
