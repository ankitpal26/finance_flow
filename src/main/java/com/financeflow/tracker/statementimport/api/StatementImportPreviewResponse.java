package com.financeflow.tracker.statementimport.api;

import com.financeflow.tracker.common.web.PageResponse;
import com.financeflow.tracker.statementimport.domain.StatementImportStatus;

import java.util.List;
import java.util.UUID;

public record StatementImportPreviewResponse(
        UUID importId,
        StatementImportStatus status,
        ImportSummary summary,
        PageResponse<StatementImportRowResponse> rows,
        List<String> warnings
) {}
