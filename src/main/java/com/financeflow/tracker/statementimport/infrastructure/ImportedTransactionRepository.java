package com.financeflow.tracker.statementimport.infrastructure;

import com.financeflow.tracker.statementimport.domain.ImportedTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ImportedTransactionRepository extends JpaRepository<ImportedTransaction, UUID> {
    Optional<ImportedTransaction> findByUserIdAndDeduplicationHash(UUID userId, String deduplicationHash);

    Optional<ImportedTransaction> findBySourceImportRowIdAndUserId(UUID sourceImportRowId, UUID userId);

    List<ImportedTransaction> findAllByUserIdAndDeduplicationHashIn(UUID userId, Collection<String> hashes);
}
