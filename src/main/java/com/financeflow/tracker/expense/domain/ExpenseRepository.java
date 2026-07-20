package com.financeflow.tracker.expense.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, UUID>, JpaSpecificationExecutor<Expense> {
    Optional<Expense> findByIdAndUserIdAndDeletedAtIsNull(UUID id, UUID userId);
    Optional<Expense> findByUserIdAndClientRequestIdAndDeletedAtIsNull(UUID userId, String clientRequestId);
    boolean existsByUserIdAndSourceTransactionIdAndDeletedAtIsNull(UUID userId, UUID sourceTransactionId);
    List<Expense> findAllByUserIdAndDeletedAtIsNullOrderByExpenseDateDescCreatedAtDesc(UUID userId);
}
