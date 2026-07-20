package com.financeflow.tracker.statementimport.api;

import com.financeflow.tracker.statementimport.domain.StatementImportStatus;

import java.util.UUID;

public record CommitStatementImportResponse(
        UUID importId,
        StatementImportStatus status,
        int selectedRows,
        int canonicalTransactionsCreated,
        int createdExpenses,
        int duplicatesSkipped,
        int invalidRowsSkipped,
        int nonExpenseRowsProcessed,
        int merchantRulesCreated
) {}
