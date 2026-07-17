package com.financeflow.tracker.financial.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface FinancialSettingsRepository extends JpaRepository<FinancialSettings, UUID> {
}
