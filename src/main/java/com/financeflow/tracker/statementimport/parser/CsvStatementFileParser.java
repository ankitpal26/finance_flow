package com.financeflow.tracker.statementimport.parser;

import com.financeflow.tracker.common.error.ApiException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class CsvStatementFileParser implements StatementFileParser {
    @Override
    public boolean supports(String fileType) {
        return "CSV".equals(fileType);
    }

    @Override
    public ParsedStatementFile parse(String fileType, byte[] content, int maxRows, int maxColumns, int sampleLimit) {
        try {
            char delimiter = detectDelimiter(content);
            CSVFormat format = CSVFormat.DEFAULT.builder()
                    .setDelimiter(delimiter)
                    .setIgnoreEmptyLines(true)
                    .setTrim(false)
                    .get();
            try (CSVParser parser = format.parse(new InputStreamReader(
                    new ByteArrayInputStream(content), StandardCharsets.UTF_8))) {
                List<CSVRecord> records = parser.getRecords();
                if (records.isEmpty()) {
                    throw ApiException.badRequest("STATEMENT_HEADERS_NOT_FOUND", "No CSV headers were found.");
                }
                List<String> headers = sanitizeHeaders(records.getFirst().toList());
                if (headers.isEmpty()) {
                    throw ApiException.badRequest("STATEMENT_HEADERS_NOT_FOUND", "No CSV headers were found.");
                }
                if (headers.size() > maxColumns) {
                    throw ApiException.badRequest("STATEMENT_MAPPING_INVALID", "The statement has too many columns.");
                }
                List<ParsedStatementRow> rows = new ArrayList<>();
                int limit = sampleLimit > 0 ? Math.min(sampleLimit, maxRows) : maxRows;
                for (int i = 1; i < records.size(); i++) {
                    if (rows.size() >= limit) break;
                    CSVRecord record = records.get(i);
                    if (record.size() > maxColumns) {
                        throw ApiException.badRequest("STATEMENT_MAPPING_INVALID", "The statement has too many columns.");
                    }
                    Map<String, String> values = new LinkedHashMap<>();
                    boolean anyValue = false;
                    for (int column = 0; column < headers.size(); column++) {
                        String value = column < record.size() ? record.get(column) : "";
                        if (!value.isBlank()) anyValue = true;
                        values.put(headers.get(column), value);
                    }
                    if (anyValue) {
                        rows.add(new ParsedStatementRow(i + 1, values, Set.of()));
                    }
                }
                if (sampleLimit <= 0 && records.size() - 1 > maxRows) {
                    throw ApiException.badRequest("STATEMENT_ROW_LIMIT_EXCEEDED", "The statement exceeds the row limit.");
                }
                return new ParsedStatementFile(fileType, "CSV", headers, rows, List.of(), List.of());
            }
        } catch (ApiException exception) {
            throw exception;
        } catch (IOException exception) {
            throw ApiException.badRequest("STATEMENT_PARSE_FAILED", "The CSV statement could not be parsed.");
        }
    }

    private List<String> sanitizeHeaders(List<String> rawHeaders) {
        List<String> headers = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : rawHeaders) {
            String header = raw == null ? "" : raw.replace("\uFEFF", "").strip();
            if (header.isBlank()) continue;
            if (!seen.add(header)) {
                throw ApiException.badRequest("STATEMENT_MAPPING_INVALID", "Duplicate header '" + header + "' was found.");
            }
            headers.add(header);
        }
        return headers;
    }

    private char detectDelimiter(byte[] content) {
        String text = new String(content, 0, Math.min(content.length, 4096), StandardCharsets.UTF_8);
        String firstLine = text.lines().filter(line -> !line.isBlank()).findFirst().orElse("");
        int commas = count(firstLine, ',');
        int semicolons = count(firstLine, ';');
        int tabs = count(firstLine, '\t');
        if (tabs > commas && tabs >= semicolons) return '\t';
        if (semicolons > commas) return ';';
        return ',';
    }

    private int count(String value, char candidate) {
        int count = 0;
        boolean quoted = false;
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (current == '"') quoted = !quoted;
            if (!quoted && current == candidate) count++;
        }
        return count;
    }
}
