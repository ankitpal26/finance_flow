package com.financeflow.tracker.statementimport.parser;

import java.util.Map;
import java.util.Set;

public record ParsedStatementRow(
        int rowNumber,
        Map<String, String> values,
        Set<String> formulaColumns
) {
    public String value(String column) {
        return column == null ? null : values.get(column);
    }

    public boolean formulaIn(String column) {
        return column != null && formulaColumns.contains(column);
    }
}
