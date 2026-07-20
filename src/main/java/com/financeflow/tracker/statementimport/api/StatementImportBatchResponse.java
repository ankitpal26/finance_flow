package com.financeflow.tracker.statementimport.api;

import com.financeflow.tracker.statementimport.domain.StatementImportStatus;

import java.time.Instant;
import java.util.UUID;

public record StatementImportBatchResponse(
        UUID id,
        String accountLabel,
        String originalFileName,
        String fileType,
        StatementImportStatus status,
        ImportSummary summary,
        int committedRows,
        long version,
        Instant createdAt,
        Instant updatedAt,
        Instant committedAt
) {}
