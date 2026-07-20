package com.financeflow.tracker.statementimport.application;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "finance.statement-import")
public class StatementImportProperties {
    private long maxFileSizeBytes = 10_485_760;
    private int maxRows = 10_000;
    private int maxColumns = 100;
    private int previewSampleRows = 10;
    private int abandonedPreviewRetentionDays = 30;

    public long getMaxFileSizeBytes() { return maxFileSizeBytes; }
    public void setMaxFileSizeBytes(long maxFileSizeBytes) { this.maxFileSizeBytes = maxFileSizeBytes; }
    public int getMaxRows() { return maxRows; }
    public void setMaxRows(int maxRows) { this.maxRows = maxRows; }
    public int getMaxColumns() { return maxColumns; }
    public void setMaxColumns(int maxColumns) { this.maxColumns = maxColumns; }
    public int getPreviewSampleRows() { return previewSampleRows; }
    public void setPreviewSampleRows(int previewSampleRows) { this.previewSampleRows = previewSampleRows; }
    public int getAbandonedPreviewRetentionDays() { return abandonedPreviewRetentionDays; }
    public void setAbandonedPreviewRetentionDays(int abandonedPreviewRetentionDays) {
        this.abandonedPreviewRetentionDays = abandonedPreviewRetentionDays;
    }
}
