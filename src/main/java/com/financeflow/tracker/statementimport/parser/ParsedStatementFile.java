package com.financeflow.tracker.statementimport.parser;

import java.util.List;

public record ParsedStatementFile(
        String fileType,
        String parserName,
        List<String> headers,
        List<ParsedStatementRow> rows,
        List<String> sheetNames,
        List<String> warnings
) {}
