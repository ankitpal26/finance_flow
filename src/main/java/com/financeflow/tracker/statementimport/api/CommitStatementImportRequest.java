package com.financeflow.tracker.statementimport.api;

import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CommitStatementImportRequest(
        @Size(max = 10000) List<UUID> rowIds,
        Boolean createMerchantRules
) {}
