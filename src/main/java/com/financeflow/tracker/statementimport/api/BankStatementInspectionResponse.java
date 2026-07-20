package com.financeflow.tracker.statementimport.api;

import java.util.List;
import java.util.Map;

public record BankStatementInspectionResponse(
        String fileName,
        String fileType,
        List<String> headers,
        List<Map<String, String>> sampleRows,
        StatementColumnMappingRequest detectedMapping,
        Map<String, Double> mappingConfidence,
        double overallConfidence,
        List<String> warnings
) {}
