package com.financeflow.tracker.statementimport.infrastructure;

import com.financeflow.tracker.statementimport.domain.ImportRowStatus;
import com.financeflow.tracker.statementimport.domain.StatementImportRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StatementImportRowRepository extends JpaRepository<StatementImportRow, UUID>,
        JpaSpecificationExecutor<StatementImportRow> {
    Optional<StatementImportRow> findByIdAndImportBatchIdAndUserId(UUID id, UUID importBatchId, UUID userId);

    List<StatementImportRow> findAllByImportBatchIdAndUserIdOrderByRowNumberAsc(UUID importBatchId, UUID userId);

    List<StatementImportRow> findAllByImportBatchIdAndUserIdAndIdInOrderByRowNumberAsc(
            UUID importBatchId, UUID userId, Collection<UUID> ids);

    long countByImportBatchIdAndUserIdAndReviewStatus(UUID importBatchId, UUID userId, ImportRowStatus status);

    void deleteAllByImportBatchId(UUID importBatchId);
}
