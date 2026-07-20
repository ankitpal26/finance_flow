package com.financeflow.tracker.statementimport.application;

import com.financeflow.tracker.audit.application.SecurityAuditService;
import com.financeflow.tracker.audit.domain.AuditResult;
import com.financeflow.tracker.category.domain.ExpenseCategory;
import com.financeflow.tracker.category.domain.ExpenseCategoryRepository;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.expense.domain.Expense;
import com.financeflow.tracker.expense.domain.ExpenseRepository;
import com.financeflow.tracker.merchantrule.application.MerchantRuleEngine;
import com.financeflow.tracker.merchantrule.domain.MerchantCategoryRule;
import com.financeflow.tracker.merchantrule.domain.MerchantRuleMatchField;
import com.financeflow.tracker.merchantrule.domain.MerchantRuleMatchType;
import com.financeflow.tracker.merchantrule.infrastructure.MerchantCategoryRuleRepository;
import com.financeflow.tracker.notification.application.BudgetAlertService;
import com.financeflow.tracker.payment.domain.PaymentMethod;
import com.financeflow.tracker.payment.domain.PaymentMethodRepository;
import com.financeflow.tracker.statementimport.api.CommitStatementImportRequest;
import com.financeflow.tracker.statementimport.api.CommitStatementImportResponse;
import com.financeflow.tracker.statementimport.domain.ImportRowStatus;
import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import com.financeflow.tracker.statementimport.domain.StatementImportBatch;
import com.financeflow.tracker.statementimport.domain.StatementImportRow;
import com.financeflow.tracker.statementimport.domain.StatementImportStatus;
import com.financeflow.tracker.statementimport.domain.TransactionClassification;
import com.financeflow.tracker.statementimport.domain.TransactionDirection;
import com.financeflow.tracker.statementimport.infrastructure.ImportedTransactionRepository;
import com.financeflow.tracker.statementimport.infrastructure.StatementImportBatchRepository;
import com.financeflow.tracker.statementimport.infrastructure.StatementImportRowRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class StatementCommitService {
    private final StatementImportBatchRepository batches;
    private final StatementImportRowRepository rows;
    private final ImportedTransactionRepository importedTransactions;
    private final ExpenseRepository expenses;
    private final ExpenseCategoryRepository categories;
    private final PaymentMethodRepository paymentMethods;
    private final MerchantRuleEngine merchantRuleEngine;
    private final MerchantCategoryRuleRepository merchantRules;
    private final NamedParameterJdbcTemplate jdbc;
    private final SecurityAuditService audit;
    private final BudgetAlertService budgetAlerts;

    public StatementCommitService(StatementImportBatchRepository batches, StatementImportRowRepository rows,
                                  ImportedTransactionRepository importedTransactions, ExpenseRepository expenses,
                                  ExpenseCategoryRepository categories, PaymentMethodRepository paymentMethods,
                                  MerchantRuleEngine merchantRuleEngine,
                                  MerchantCategoryRuleRepository merchantRules,
                                  NamedParameterJdbcTemplate jdbc,
                                  SecurityAuditService audit,
                                  BudgetAlertService budgetAlerts) {
        this.batches = batches;
        this.rows = rows;
        this.importedTransactions = importedTransactions;
        this.expenses = expenses;
        this.categories = categories;
        this.paymentMethods = paymentMethods;
        this.merchantRuleEngine = merchantRuleEngine;
        this.merchantRules = merchantRules;
        this.jdbc = jdbc;
        this.audit = audit;
        this.budgetAlerts = budgetAlerts;
    }

    @Transactional
    public CommitStatementImportResponse commit(UUID importId, CommitStatementImportRequest request,
                                                RequestMetadata metadata) {
        UUID userId = CurrentUser.requireId();
        StatementImportBatch batch = batches.findWithLockByIdAndUserId(importId, userId)
                .orElseThrow(() -> ApiException.notFound("IMPORT_NOT_FOUND", "Import was not found."));
        if (batch.getStatus() == StatementImportStatus.CANCELLED) {
            throw ApiException.conflict("IMPORT_ALREADY_COMMITTED", "The import has been cancelled.");
        }
        if (batch.getStatus() == StatementImportStatus.COMMITTED
                || batch.getStatus() == StatementImportStatus.PARTIALLY_COMMITTED) {
            return new CommitStatementImportResponse(batch.getId(), batch.getStatus(), batch.getSelectedRows(),
                    0, 0, 0, 0, 0, 0);
        }
        batch.startCommitting();

        List<StatementImportRow> selectedRows = selectedRows(batch, request);
        List<MerchantCategoryRule> activeRules = merchantRuleEngine.activeRules(userId);
        int canonicalCreated = 0;
        int createdExpenses = 0;
        int duplicatesSkipped = 0;
        int invalidSkipped = 0;
        int nonExpenseRows = 0;
        int merchantRulesCreated = 0;

        for (StatementImportRow row : selectedRows) {
            if (row.getReviewStatus() == ImportRowStatus.COMMITTED) continue;
            if (!row.isIncludeInCommit()) continue;
            if (row.getReviewStatus() == ImportRowStatus.INVALID) {
                invalidSkipped++;
                continue;
            }
            if (row.getReviewStatus() == ImportRowStatus.DUPLICATE || row.getDuplicateTransactionId() != null) {
                duplicatesSkipped++;
                continue;
            }

            UUID transactionId = UUID.randomUUID();
            boolean inserted = insertCanonical(transactionId, batch, row);
            if (!inserted) {
                importedTransactions.findByUserIdAndDeduplicationHash(userId, row.getDeduplicationHash())
                        .ifPresent(existing -> row.markDuplicate(existing.getId()));
                duplicatesSkipped++;
                continue;
            }
            canonicalCreated++;

            if (row.getDirection() == TransactionDirection.DEBIT
                    && row.getClassification() == TransactionClassification.EXPENSE) {
                createdExpenses += createExpense(userId, transactionId, row);
            } else {
                nonExpenseRows++;
            }

            var matchedRule = merchantRuleEngine.match(activeRules, row.getMerchantName(), row.getNarration(),
                    row.getCounterpartyVpa(), row.getReferenceNumber(), row.getPaymentChannel());
            matchedRule.ifPresent(MerchantCategoryRule::incrementTimesUsed);
            if (Boolean.TRUE.equals(request.createMerchantRules()) && row.isRememberMerchantRule()) {
                merchantRulesCreated += createMerchantRule(userId, row);
            }
            row.markCommitted();
        }

        int selected = selectedRows.size();
        StatementImportStatus status = duplicatesSkipped > 0 || invalidSkipped > 0
                ? StatementImportStatus.PARTIALLY_COMMITTED : StatementImportStatus.COMMITTED;
        batch.updateCounters(batch.getTotalRows(), batch.getValidRows(), batch.getInvalidRows(),
                batch.getDuplicateRows() + duplicatesSkipped, selected);
        batch.finishCommit(canonicalCreated, status);
        audit.record(userId, "BANK_STATEMENT_IMPORT_COMMITTED", AuditResult.SUCCESS, metadata,
                "STATEMENT_IMPORT", batch.getId().toString(),
                Map.of("selectedRows", selected, "canonicalTransactionsCreated", canonicalCreated,
                        "createdExpenses", createdExpenses));
        return new CommitStatementImportResponse(batch.getId(), batch.getStatus(), selected, canonicalCreated,
                createdExpenses, duplicatesSkipped, invalidSkipped, nonExpenseRows, merchantRulesCreated);
    }

    private List<StatementImportRow> selectedRows(StatementImportBatch batch, CommitStatementImportRequest request) {
        if (request.rowIds() == null || request.rowIds().isEmpty()) {
            return rows.findAllByImportBatchIdAndUserIdOrderByRowNumberAsc(batch.getId(), batch.getUserId()).stream()
                    .filter(StatementImportRow::isIncludeInCommit)
                    .toList();
        }
        Set<UUID> requested = new LinkedHashSet<>(request.rowIds());
        List<StatementImportRow> selected = rows.findAllByImportBatchIdAndUserIdAndIdInOrderByRowNumberAsc(
                batch.getId(), batch.getUserId(), requested);
        if (selected.size() != requested.size()) {
            throw ApiException.notFound("IMPORT_ROW_INVALID", "One or more import rows were not found.");
        }
        return selected;
    }

    private boolean insertCanonical(UUID transactionId, StatementImportBatch batch, StatementImportRow row) {
        int updated = jdbc.update("""
                INSERT INTO imported_transaction (
                    id, user_id, source, account_label, deduplication_hash, deduplication_strength,
                    transaction_date, transaction_timestamp, direction, amount, currency_code,
                    payment_channel, narration, reference_number, merchant_name, counterparty_vpa,
                    classification, category_id, payment_method_id, source_import_batch_id,
                    source_import_row_id, created_at
                ) VALUES (
                    :id, :userId, 'BANK_STATEMENT', :accountLabel, :deduplicationHash, :deduplicationStrength,
                    :transactionDate, :transactionTimestamp, :direction, :amount, :currencyCode,
                    :paymentChannel, :narration, :referenceNumber, :merchantName, :counterpartyVpa,
                    :classification, :categoryId, :paymentMethodId, :batchId, :rowId, CURRENT_TIMESTAMP(6)
                )
                ON DUPLICATE KEY UPDATE id = id
                """, new MapSqlParameterSource()
                .addValue("id", transactionId.toString())
                .addValue("userId", row.getUserId().toString())
                .addValue("accountLabel", batch.getAccountLabel())
                .addValue("deduplicationHash", row.getDeduplicationHash())
                .addValue("deduplicationStrength", row.getDeduplicationStrength().name())
                .addValue("transactionDate", row.getTransactionDate())
                .addValue("transactionTimestamp", row.getTransactionTimestamp())
                .addValue("direction", row.getDirection().name())
                .addValue("amount", row.getAmount())
                .addValue("currencyCode", row.getCurrencyCode())
                .addValue("paymentChannel", row.getPaymentChannel() == null ? null : row.getPaymentChannel().name())
                .addValue("narration", row.getNarration())
                .addValue("referenceNumber", row.getReferenceNumber())
                .addValue("merchantName", row.getMerchantName())
                .addValue("counterpartyVpa", row.getCounterpartyVpa())
                .addValue("classification", row.getClassification().name())
                .addValue("categoryId", row.getConfirmedCategoryId() == null ? null : row.getConfirmedCategoryId().toString())
                .addValue("paymentMethodId", row.getConfirmedPaymentMethodId() == null ? null : row.getConfirmedPaymentMethodId().toString())
                .addValue("batchId", batch.getId().toString())
                .addValue("rowId", row.getId().toString()));
        return updated == 1;
    }

    private int createExpense(UUID userId, UUID transactionId, StatementImportRow row) {
        if (row.getConfirmedCategoryId() == null) {
            throw ApiException.unprocessable("IMPORT_CATEGORY_REQUIRED", "Confirm a category before committing expense rows.");
        }
        if (row.getConfirmedPaymentMethodId() == null) {
            throw ApiException.unprocessable("IMPORT_PAYMENT_METHOD_REQUIRED", "Confirm a payment method before committing expense rows.");
        }
        ExpenseCategory category = categories.findByIdAndUserId(row.getConfirmedCategoryId(), userId)
                .filter(ExpenseCategory::isActive)
                .orElseThrow(() -> ApiException.notFound("CATEGORY_NOT_FOUND", "Category was not found."));
        PaymentMethod paymentMethod = paymentMethods.findByIdAndUserId(row.getConfirmedPaymentMethodId(), userId)
                .filter(PaymentMethod::isActive)
                .orElseThrow(() -> ApiException.notFound("PAYMENT_METHOD_NOT_FOUND", "Payment method was not found."));
        if (expenses.existsByUserIdAndSourceTransactionIdAndDeletedAtIsNull(userId, transactionId)) {
            return 0;
        }
        Expense saved = expenses.save(Expense.createImported(userId, row.getTransactionDate(), description(row),
                category.getId(), paymentMethod.getId(), category.getBudgetBucket(), row.getAmount(),
                row.getCurrencyCode(), notes(row), transactionId,
                row.getConfidenceScore() != null && row.getConfidenceScore().compareTo(new BigDecimal("0.75")) >= 0,
                row.getConfidenceScore()));
        expenses.flush();
        budgetAlerts.evaluateCurrentSpend(userId, saved.getExpenseDate(), saved.getBucketSnapshot());
        return 1;
    }

    private int createMerchantRule(UUID userId, StatementImportRow row) {
        MerchantRuleMatchField field;
        String value;
        MerchantRuleMatchType type;
        if (row.getCounterpartyVpa() != null) {
            field = MerchantRuleMatchField.COUNTERPARTY_VPA;
            value = row.getCounterpartyVpa();
            type = MerchantRuleMatchType.EXACT;
        } else if (row.getMerchantName() != null) {
            field = MerchantRuleMatchField.MERCHANT_NAME;
            value = row.getMerchantName();
            type = MerchantRuleMatchType.EXACT;
        } else if (row.getNarration() != null) {
            field = MerchantRuleMatchField.NARRATION;
            value = row.getNarration().length() > 250 ? row.getNarration().substring(0, 250) : row.getNarration();
            type = MerchantRuleMatchType.CONTAINS;
        } else {
            return 0;
        }
        UUID ruleId = UUID.randomUUID();
        int updated = jdbc.update("""
                INSERT INTO merchant_category_rule (
                    id, user_id, rule_name, match_field, match_type, match_value, normalized_match_value,
                    classification, category_id, payment_method_id, payment_channel, priority, active,
                    times_used, created_at, updated_at, version
                ) VALUES (
                    :id, :userId, :ruleName, :matchField, :matchType, :matchValue, :normalizedMatchValue,
                    :classification, :categoryId, :paymentMethodId, :paymentChannel, 100, true,
                    1, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6), 0
                )
                ON DUPLICATE KEY UPDATE id = id
                """, new MapSqlParameterSource()
                .addValue("id", ruleId.toString())
                .addValue("userId", userId.toString())
                .addValue("ruleName", truncate("Imported " + value, 150))
                .addValue("matchField", field.name())
                .addValue("matchType", type.name())
                .addValue("matchValue", truncate(value, 250))
                .addValue("normalizedMatchValue", MerchantCategoryRule.normalize(value))
                .addValue("classification", row.getClassification().name())
                .addValue("categoryId", row.getConfirmedCategoryId() == null ? null : row.getConfirmedCategoryId().toString())
                .addValue("paymentMethodId", row.getConfirmedPaymentMethodId() == null ? null : row.getConfirmedPaymentMethodId().toString())
                .addValue("paymentChannel", row.getPaymentChannel() == null ? null : row.getPaymentChannel().name()));
        return updated == 1 ? 1 : 0;
    }

    private String description(StatementImportRow row) {
        String value = row.getMerchantName() == null ? row.getNarration() : row.getMerchantName();
        if (value == null || value.isBlank()) value = "Imported bank transaction";
        return value.length() <= 200 ? value : value.substring(0, 200);
    }

    private String notes(StatementImportRow row) {
        String value = "Imported from bank statement row " + row.getRowNumber();
        if (row.getReferenceNumber() != null) value += "; reference " + row.getReferenceNumber();
        return value;
    }

    private String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
