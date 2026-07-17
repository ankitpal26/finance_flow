package com.financeflow.tracker.financial.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnnualFinancialPlanRepository extends JpaRepository<AnnualFinancialPlan, UUID> {
    Optional<AnnualFinancialPlan> findByUserIdAndPlanYear(UUID userId, int planYear);
    List<AnnualFinancialPlan> findAllByUserIdAndPlanYearBetweenOrderByPlanYearAsc(UUID userId, int startYear, int endYear);
    void deleteAllByUserIdAndSourceAndPlanYearGreaterThanEqual(UUID userId, AnnualPlanSource source, int year);
}
