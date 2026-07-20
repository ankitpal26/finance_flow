package com.financeflow.tracker.statementimport.application;

import com.financeflow.tracker.statementimport.domain.StatementImportStatus;
import com.financeflow.tracker.statementimport.infrastructure.StatementImportBatchRepository;
import com.financeflow.tracker.statementimport.infrastructure.StatementImportRowRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public class ImportCleanupService {
    private static final List<StatementImportStatus> ELIGIBLE_STATUSES = List.of(
            StatementImportStatus.PREVIEW_READY,
            StatementImportStatus.FAILED,
            StatementImportStatus.CANCELLED
    );

    private final StatementImportBatchRepository batches;
    private final StatementImportRowRepository rows;
    private final StatementImportProperties properties;

    public ImportCleanupService(StatementImportBatchRepository batches, StatementImportRowRepository rows,
                                StatementImportProperties properties) {
        this.batches = batches;
        this.rows = rows;
        this.properties = properties;
    }

    @Scheduled(cron = "${finance.statement-import.cleanup-cron:0 17 3 * * *}")
    @Transactional
    public void cleanupAbandonedPreviews() {
        Instant cutoff = Instant.now().minus(properties.getAbandonedPreviewRetentionDays(), ChronoUnit.DAYS);
        batches.findAllByStatusInAndCreatedAtBefore(ELIGIBLE_STATUSES, cutoff).forEach(batch -> {
            rows.deleteAllByImportBatchId(batch.getId());
            batches.delete(batch);
        });
    }
}
