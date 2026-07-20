package com.financeflow.tracker.statementimport.infrastructure;

import com.financeflow.tracker.statementimport.domain.StatementImportBatch;
import com.financeflow.tracker.statementimport.domain.StatementImportStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StatementImportBatchRepository extends JpaRepository<StatementImportBatch, UUID> {
    Optional<StatementImportBatch> findByIdAndUserId(UUID id, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StatementImportBatch> findWithLockByIdAndUserId(UUID id, UUID userId);

    Page<StatementImportBatch> findAllByUserId(UUID userId, Pageable pageable);

    List<StatementImportBatch> findAllByStatusInAndCreatedAtBefore(
            Collection<StatementImportStatus> statuses, Instant cutoff);
}
