package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.statementimport.domain.StatementImportBatch;
import org.springframework.stereotype.Service;

@Service
public class ImportAlertService {
    private final NotificationOutboxService outbox;

    public ImportAlertService(NotificationOutboxService outbox) {
        this.outbox = outbox;
    }

    public void previewReady(StatementImportBatch batch) {
        if (batch.getInvalidRows() > 0 || batch.getDuplicateRows() > 0) {
            outbox.enqueueImportReview(batch.getUserId(), batch.getId());
        }
    }
}
