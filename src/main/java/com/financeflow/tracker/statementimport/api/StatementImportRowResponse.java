package com.financeflow.tracker.statementimport.api;

import com.financeflow.tracker.statementimport.domain.DeduplicationStrength;
import com.financeflow.tracker.statementimport.domain.ImportRowStatus;
import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import com.financeflow.tracker.statementimport.domain.TransactionClassification;
import com.financeflow.tracker.statementimport.domain.TransactionDirection;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record StatementImportRowResponse(
        UUID id,
        int rowNumber,
        LocalDate transactionDate,
        Instant transactionTimestamp,
        TransactionDirection direction,
        BigDecimal amount,
        String currencyCode,
        PaymentChannel paymentChannel,
        String narration,
        String referenceNumber,
        String merchantName,
        String counterpartyVpa,
        TransactionClassification classification,
        ImportRowStatus reviewStatus,
        boolean includeInCommit,
        Lookup suggestedCategory,
        Lookup confirmedCategory,
        Lookup suggestedPaymentMethod,
        Lookup confirmedPaymentMethod,
        BigDecimal confidenceScore,
        DeduplicationStrength deduplicationStrength,
        boolean duplicate,
        String validationError,
        boolean rememberMerchantRule,
        long version
) {
    public record Lookup(UUID id, String name) {}
}
