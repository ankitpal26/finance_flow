package com.financeflow.tracker.statementimport.api;

import jakarta.validation.constraints.Size;

public record StatementColumnMappingRequest(
        @Size(max = 100) String transactionDateColumn,
        @Size(max = 100) String transactionTimeColumn,
        @Size(max = 100) String transactionTimestampColumn,
        @Size(max = 100) String valueDateColumn,
        @Size(max = 100) String narrationColumn,
        @Size(max = 100) String referenceNumberColumn,
        @Size(max = 100) String debitAmountColumn,
        @Size(max = 100) String creditAmountColumn,
        @Size(max = 100) String amountColumn,
        @Size(max = 100) String directionColumn,
        @Size(max = 100) String balanceColumn,
        @Size(max = 100) String paymentChannelColumn,
        @Size(max = 100) String merchantNameColumn,
        @Size(max = 100) String counterpartyVpaColumn,
        @Size(max = 100) String accountLabel,
        @Size(max = 3) String currencyCode,
        @Size(max = 40) String dateFormat,
        @Size(max = 4) String decimalSeparator,
        @Size(max = 4) String thousandsSeparator,
        Boolean negativeAmountMeansDebit
) {}
