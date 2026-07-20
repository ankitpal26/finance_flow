package com.financeflow.tracker.statementimport.parser;

import com.financeflow.tracker.statementimport.domain.TransactionDirection;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record NormalizedStatementRow(
        int rowNumber,
        boolean valid,
        String validationError,
        LocalDate transactionDate,
        Instant transactionTimestamp,
        LocalDate valueDate,
        TransactionDirection direction,
        BigDecimal amount,
        String currencyCode,
        String narration,
        String referenceNumber,
        String merchantName,
        String counterpartyVpa,
        BigDecimal balanceAfterTransaction
) {}
