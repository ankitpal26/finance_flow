package com.financeflow.tracker.statementimport.domain;

import com.financeflow.tracker.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "statement_import_batch")
public class StatementImportBatch extends BaseEntity {
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "account_label", length = 100)
    private String accountLabel;

    @Column(name = "original_file_name", nullable = false, length = 255)
    private String originalFileName;

    @Column(name = "file_type", nullable = false, length = 20)
    private String fileType;

    @Column(name = "file_sha256", nullable = false, length = 64, columnDefinition = "char(64)")
    private String fileSha256;

    @Column(name = "parser_name", nullable = false, length = 100)
    private String parserName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatementImportStatus status;

    @Column(name = "column_mapping_json", columnDefinition = "json")
    private String columnMappingJson;

    @Column(name = "total_rows", nullable = false)
    private int totalRows;

    @Column(name = "valid_rows", nullable = false)
    private int validRows;

    @Column(name = "invalid_rows", nullable = false)
    private int invalidRows;

    @Column(name = "duplicate_rows", nullable = false)
    private int duplicateRows;

    @Column(name = "selected_rows", nullable = false)
    private int selectedRows;

    @Column(name = "committed_rows", nullable = false)
    private int committedRows;

    @Column(name = "committed_at")
    private Instant committedAt;

    protected StatementImportBatch() {}

    public static StatementImportBatch preview(UUID userId, String accountLabel, String fileName,
                                               String fileType, String fileSha256,
                                               String parserName, String columnMappingJson) {
        StatementImportBatch batch = new StatementImportBatch();
        batch.userId = userId;
        batch.accountLabel = blankToNull(accountLabel);
        batch.originalFileName = fileName;
        batch.fileType = fileType;
        batch.fileSha256 = fileSha256;
        batch.parserName = parserName;
        batch.status = StatementImportStatus.PREVIEW_READY;
        batch.columnMappingJson = columnMappingJson;
        return batch;
    }

    public void updateCounters(int totalRows, int validRows, int invalidRows, int duplicateRows, int selectedRows) {
        this.totalRows = totalRows;
        this.validRows = validRows;
        this.invalidRows = invalidRows;
        this.duplicateRows = duplicateRows;
        this.selectedRows = selectedRows;
    }

    public void startCommitting() {
        this.status = StatementImportStatus.COMMITTING;
    }

    public void finishCommit(int committedRows, StatementImportStatus status) {
        this.committedRows = committedRows;
        this.status = status;
        this.committedAt = Instant.now();
    }

    public void cancel() {
        this.status = StatementImportStatus.CANCELLED;
    }

    public void fail() {
        this.status = StatementImportStatus.FAILED;
    }

    public UUID getUserId() { return userId; }
    public String getAccountLabel() { return accountLabel; }
    public String getOriginalFileName() { return originalFileName; }
    public String getFileType() { return fileType; }
    public String getFileSha256() { return fileSha256; }
    public String getParserName() { return parserName; }
    public StatementImportStatus getStatus() { return status; }
    public String getColumnMappingJson() { return columnMappingJson; }
    public int getTotalRows() { return totalRows; }
    public int getValidRows() { return validRows; }
    public int getInvalidRows() { return invalidRows; }
    public int getDuplicateRows() { return duplicateRows; }
    public int getSelectedRows() { return selectedRows; }
    public int getCommittedRows() { return committedRows; }
    public Instant getCommittedAt() { return committedAt; }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
