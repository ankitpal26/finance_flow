package com.financeflow.tracker.category.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseCategoryRepository extends JpaRepository<ExpenseCategory, UUID> {
    List<ExpenseCategory> findAllByUserIdOrderBySortOrderAscNameAsc(UUID userId);
    List<ExpenseCategory> findAllByUserIdAndActiveTrueOrderBySortOrderAscNameAsc(UUID userId);
    Optional<ExpenseCategory> findByIdAndUserId(UUID id, UUID userId);
    boolean existsByUserIdAndNameIgnoreCase(UUID userId, String name);
    long countByUserId(UUID userId);
}
