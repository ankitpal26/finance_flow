package com.financeflow.tracker.statementimport.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "imported_transaction")
public class ImportedTransaction {
    public static final String SOURCE_BANK_STATEMENT = "BANK_STATEMENT";

    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 30)
    private String source;

    @Column(name = "account_label", length = 100)
    private String accountLabel;

    @Column(name = "deduplication_hash", nullable = false, length = 64, columnDefinition = "char(64)")
    private String deduplicationHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "deduplication_strength", nullable = false, length = 20)
    private DeduplicationStrength deduplicationStrength;

    @Column(name = "transaction_date", nullable = false)
    private LocalDate transactionDate;

    @Column(name = "transaction_timestamp")
    private Instant transactionTimestamp;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransactionDirection direction;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency_code", nullable = false, length = 3, columnDefinition = "char(3)")
    private String currencyCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_channel", length = 30)
    private PaymentChannel paymentChannel;

    @Column(length = 1000)
    private String narration;

    @Column(name = "reference_number", length = 200)
    private String referenceNumber;

    @Column(name = "merchant_name", length = 250)
    private String merchantName;

    @Column(name = "counterparty_vpa", length = 250)
    private String counterpartyVpa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TransactionClassification classification;

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(name = "payment_method_id")
    private UUID paymentMethodId;

    @Column(name = "source_import_batch_id", nullable = false)
    private UUID sourceImportBatchId;

    @Column(name = "source_import_row_id", nullable = false)
    private UUID sourceImportRowId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ImportedTransaction() {}

    public static ImportedTransaction fromRow(StatementImportBatch batch, StatementImportRow row) {
        ImportedTransaction transaction = new ImportedTransaction();
        transaction.userId = row.getUserId();
        transaction.source = SOURCE_BANK_STATEMENT;
        transaction.accountLabel = batch.getAccountLabel();
        transaction.deduplicationHash = row.getDeduplicationHash();
        transaction.deduplicationStrength = row.getDeduplicationStrength();
        transaction.transactionDate = row.getTransactionDate();
        transaction.transactionTimestamp = row.getTransactionTimestamp();
        transaction.direction = row.getDirection();
        transaction.amount = row.getAmount();
        transaction.currencyCode = row.getCurrencyCode();
        transaction.paymentChannel = row.getPaymentChannel();
        transaction.narration = row.getNarration();
        transaction.referenceNumber = row.getReferenceNumber();
        transaction.merchantName = row.getMerchantName();
        transaction.counterpartyVpa = row.getCounterpartyVpa();
        transaction.classification = row.getClassification();
        transaction.categoryId = row.getConfirmedCategoryId();
        transaction.paymentMethodId = row.getConfirmedPaymentMethodId();
        transaction.sourceImportBatchId = batch.getId();
        transaction.sourceImportRowId = row.getId();
        return transaction;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getSource() { return source; }
    public String getAccountLabel() { return accountLabel; }
    public String getDeduplicationHash() { return deduplicationHash; }
    public DeduplicationStrength getDeduplicationStrength() { return deduplicationStrength; }
    public LocalDate getTransactionDate() { return transactionDate; }
    public Instant getTransactionTimestamp() { return transactionTimestamp; }
    public TransactionDirection getDirection() { return direction; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrencyCode() { return currencyCode; }
    public PaymentChannel getPaymentChannel() { return paymentChannel; }
    public String getNarration() { return narration; }
    public String getReferenceNumber() { return referenceNumber; }
    public String getMerchantName() { return merchantName; }
    public String getCounterpartyVpa() { return counterpartyVpa; }
    public TransactionClassification getClassification() { return classification; }
    public UUID getCategoryId() { return categoryId; }
    public UUID getPaymentMethodId() { return paymentMethodId; }
    public UUID getSourceImportBatchId() { return sourceImportBatchId; }
    public UUID getSourceImportRowId() { return sourceImportRowId; }
    public Instant getCreatedAt() { return createdAt; }
}
