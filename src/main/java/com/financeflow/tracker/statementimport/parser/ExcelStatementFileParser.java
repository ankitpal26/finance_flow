package com.financeflow.tracker.statementimport.parser;

import com.financeflow.tracker.common.error.ApiException;
import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class ExcelStatementFileParser implements StatementFileParser {
    @Override
    public boolean supports(String fileType) {
        return "XLS".equals(fileType) || "XLSX".equals(fileType);
    }

    @Override
    public ParsedStatementFile parse(String fileType, byte[] content, int maxRows, int maxColumns, int sampleLimit) {
        ZipSecureFile.setMinInflateRatio(0.01d);
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            List<String> sheetNames = sheetNames(workbook);
            Sheet sheet = firstNonEmptySheet(workbook);
            if (sheet == null) {
                throw ApiException.badRequest("STATEMENT_HEADERS_NOT_FOUND", "No worksheet rows were found.");
            }
            Row headerRow = firstNonEmptyRow(sheet);
            if (headerRow == null) {
                throw ApiException.badRequest("STATEMENT_HEADERS_NOT_FOUND", "No worksheet headers were found.");
            }
            List<String> headers = headers(headerRow, maxColumns);
            List<ParsedStatementRow> rows = new ArrayList<>();
            List<String> warnings = new ArrayList<>();
            int limit = sampleLimit > 0 ? Math.min(sampleLimit, maxRows) : maxRows;
            for (int rowIndex = headerRow.getRowNum() + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                if (rows.size() >= limit) break;
                Row row = sheet.getRow(rowIndex);
                if (row == null) continue;
                Map<String, String> values = new LinkedHashMap<>();
                Set<String> formulaColumns = new LinkedHashSet<>();
                boolean anyValue = false;
                for (int column = 0; column < headers.size(); column++) {
                    Cell cell = row.getCell(column);
                    String value = cellText(cell, formulaColumns, headers.get(column), warnings);
                    if (!value.isBlank()) anyValue = true;
                    values.put(headers.get(column), value);
                }
                if (anyValue) {
                    rows.add(new ParsedStatementRow(rowIndex + 1, values, formulaColumns));
                }
            }
            if (sampleLimit <= 0 && rows.size() >= maxRows && hasMoreNonBlankRows(sheet, headerRow.getRowNum() + rows.size() + 1)) {
                throw ApiException.badRequest("STATEMENT_ROW_LIMIT_EXCEEDED", "The statement exceeds the row limit.");
            }
            return new ParsedStatementFile(fileType, "Apache POI", headers, rows, sheetNames,
                    warnings.stream().distinct().toList());
        } catch (EncryptedDocumentException exception) {
            throw ApiException.badRequest("STATEMENT_FILE_ENCRYPTED", "Encrypted statement files are not supported.");
        } catch (ApiException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw ApiException.badRequest("STATEMENT_PARSE_FAILED", "The Excel statement could not be parsed.");
        }
    }

    private List<String> sheetNames(Workbook workbook) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
            names.add(workbook.getSheetName(i));
        }
        return names;
    }

    private Sheet firstNonEmptySheet(Workbook workbook) {
        for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
            Sheet sheet = workbook.getSheetAt(i);
            if (firstNonEmptyRow(sheet) != null) return sheet;
        }
        return null;
    }

    private Row firstNonEmptyRow(Sheet sheet) {
        for (int i = sheet.getFirstRowNum(); i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            if (row == null) continue;
            for (Cell cell : row) {
                if (!cellText(cell, new LinkedHashSet<>(), "", new ArrayList<>()).isBlank()) return row;
            }
        }
        return null;
    }

    private List<String> headers(Row headerRow, int maxColumns) {
        List<String> headers = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        short last = headerRow.getLastCellNum();
        if (last > maxColumns) {
            throw ApiException.badRequest("STATEMENT_MAPPING_INVALID", "The statement has too many columns.");
        }
        for (int i = 0; i < last; i++) {
            String header = cellText(headerRow.getCell(i), new LinkedHashSet<>(), "", new ArrayList<>()).strip();
            if (header.isBlank()) continue;
            if (!seen.add(header)) {
                throw ApiException.badRequest("STATEMENT_MAPPING_INVALID", "Duplicate header '" + header + "' was found.");
            }
            headers.add(header);
        }
        if (headers.isEmpty()) {
            throw ApiException.badRequest("STATEMENT_HEADERS_NOT_FOUND", "No worksheet headers were found.");
        }
        return headers;
    }

    private String cellText(Cell cell, Set<String> formulaColumns, String column, List<String> warnings) {
        if (cell == null) return "";
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            formulaColumns.add(column);
            warnings.add("Formula cells were found. Formulas were not evaluated.");
            type = cell.getCachedFormulaResultType();
        }
        if (type == CellType.BLANK || type == CellType.ERROR) return "";
        if (type == CellType.BOOLEAN) return Boolean.toString(cell.getBooleanCellValue());
        if (type == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                var instant = cell.getDateCellValue().toInstant();
                var dateTime = instant.atZone(ZoneOffset.UTC).toLocalDateTime();
                if (dateTime.toLocalTime().toSecondOfDay() == 0) {
                    return dateTime.toLocalDate().toString();
                }
                return dateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            }
            return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        return cell.getStringCellValue() == null ? "" : cell.getStringCellValue();
    }

    private boolean hasMoreNonBlankRows(Sheet sheet, int startRow) {
        for (int i = startRow; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            if (row == null) continue;
            for (Cell cell : row) {
                if (!cellText(cell, new LinkedHashSet<>(), "", new ArrayList<>()).isBlank()) return true;
            }
        }
        return false;
    }
}
