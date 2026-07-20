package com.financeflow.tracker.statementimport.parser;

public interface StatementFileParser {
    boolean supports(String fileType);

    ParsedStatementFile parse(String fileType, byte[] content, int maxRows, int maxColumns, int sampleLimit);
}
