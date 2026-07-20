package com.financeflow.tracker.statementimport.api;

public record ImportSummary(
        int totalRows,
        int validRows,
        int invalidRows,
        int duplicateRows,
        int selectedRows
) {}
