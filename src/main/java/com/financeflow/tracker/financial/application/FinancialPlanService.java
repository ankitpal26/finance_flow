package com.financeflow.tracker.financial.application;

import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.financial.api.FinancialDtos.AnnualPlanRequest;
import com.financeflow.tracker.financial.api.FinancialDtos.AnnualPlanResponse;
import com.financeflow.tracker.financial.api.FinancialDtos.BudgetPlan;
import com.financeflow.tracker.financial.api.FinancialDtos.FinancialSettingsRequest;
import com.financeflow.tracker.financial.api.FinancialDtos.FinancialSettingsResponse;
import com.financeflow.tracker.financial.domain.AnnualFinancialPlan;
import com.financeflow.tracker.financial.domain.AnnualFinancialPlanRepository;
import com.financeflow.tracker.financial.domain.AnnualPlanSource;
import com.financeflow.tracker.financial.domain.FinancialSettings;
import com.financeflow.tracker.financial.domain.FinancialSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.Year;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class FinancialPlanService {
    private final FinancialSettingsRepository settingsRepository;
    private final AnnualFinancialPlanRepository annualPlans;

    public FinancialPlanService(FinancialSettingsRepository settingsRepository,
                                AnnualFinancialPlanRepository annualPlans) {
        this.settingsRepository = settingsRepository;
        this.annualPlans = annualPlans;
    }

    @Transactional(readOnly = true)
    public FinancialSettingsResponse getSettings() {
        return FinancialSettingsResponse.from(requireSettings(CurrentUser.requireId()));
    }

    @Transactional
    public FinancialSettingsResponse updateSettings(FinancialSettingsRequest request) {
        BudgetCalculator.validatePercentages(request.needsPercent(), request.wantsPercent(), request.savingsPercent());
        validateTimezone(request.timezone());
        UUID userId = CurrentUser.requireId();
        FinancialSettings settings = requireSettings(userId);
        settings.update(
                request.baseYear(), BudgetCalculator.money(request.baseMonthlyIncome()), request.annualGrowthPercent(),
                request.needsPercent(), request.wantsPercent(), request.savingsPercent(),
                BudgetCalculator.money(request.weeklyLimit()), request.currencyCode(), request.timezone());
        return FinancialSettingsResponse.from(settings);
    }

    @Transactional(readOnly = true)
    public List<AnnualPlanResponse> project(int startYear, int count) {
        if (count < 1 || count > 20) {
            throw ApiException.badRequest("INVALID_PROJECTION_RANGE", "Projection count must be between 1 and 20.");
        }
        UUID userId = CurrentUser.requireId();
        List<AnnualPlanResponse> result = new ArrayList<>();
        for (int year = startYear; year < startYear + count; year++) {
            result.add(toResponse(userId, year));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public AnnualPlanResponse getAnnualPlan(int year) {
        return toResponse(CurrentUser.requireId(), year);
    }

    @Transactional
    public AnnualPlanResponse upsertAnnualPlan(int year, AnnualPlanRequest request) {
        BudgetCalculator.validatePercentages(request.needsPercent(), request.wantsPercent(), request.savingsPercent());
        UUID userId = CurrentUser.requireId();
        AnnualFinancialPlan plan = annualPlans.findByUserIdAndPlanYear(userId, year)
                .orElseGet(() -> AnnualFinancialPlan.create(
                        userId, year, request.monthlyIncome(), request.needsPercent(), request.wantsPercent(),
                        request.savingsPercent(), request.weeklyLimit(), AnnualPlanSource.MANUAL));
        plan.update(BudgetCalculator.money(request.monthlyIncome()), request.needsPercent(), request.wantsPercent(),
                request.savingsPercent(), BudgetCalculator.money(request.weeklyLimit()), AnnualPlanSource.MANUAL);
        plan = annualPlans.save(plan);
        return AnnualPlanResponse.from(plan, budgetFromPlan(plan, requireSettings(userId).getCurrencyCode()));
    }

    @Transactional
    public List<AnnualPlanResponse> regenerateProjected(int startYear, int count) {
        UUID userId = CurrentUser.requireId();
        annualPlans.deleteAllByUserIdAndSourceAndPlanYearGreaterThanEqual(userId, AnnualPlanSource.PROJECTED, startYear);
        return project(startYear, count);
    }

    @Transactional
    public FinancialSettings createDefaults(UUID userId) {
        return settingsRepository.findById(userId)
                .orElseGet(() -> settingsRepository.save(FinancialSettings.defaults(userId, Year.now().getValue())));
    }

    @Transactional
    public FinancialSettings createWorkbookDefaults(UUID userId) {
        return settingsRepository.findById(userId)
                .orElseGet(() -> settingsRepository.save(FinancialSettings.workbookDefaults(userId)));
    }

    @Transactional(readOnly = true)
    public BudgetPlan resolveBudget(UUID userId, int year) {
        return annualPlans.findByUserIdAndPlanYear(userId, year)
                .map(plan -> budgetFromPlan(plan, requireSettings(userId).getCurrencyCode()))
                .orElseGet(() -> projectedBudget(requireSettings(userId), year));
    }

    private AnnualPlanResponse toResponse(UUID userId, int year) {
        FinancialSettings settings = requireSettings(userId);
        return annualPlans.findByUserIdAndPlanYear(userId, year)
                .map(plan -> AnnualPlanResponse.from(plan, budgetFromPlan(plan, settings.getCurrencyCode())))
                .orElseGet(() -> AnnualPlanResponse.projected(projectedBudget(settings, year)));
    }

    private BudgetPlan projectedBudget(FinancialSettings settings, int year) {
        return BudgetCalculator.calculate(
                year, settings.getBaseYear(), settings.getBaseMonthlyIncome(), settings.getAnnualGrowthPercent(),
                settings.getNeedsPercent(), settings.getWantsPercent(), settings.getSavingsPercent(),
                settings.getWeeklyLimit(), settings.getCurrencyCode());
    }

    private BudgetPlan budgetFromPlan(AnnualFinancialPlan plan, String currency) {
        return new BudgetPlan(
                plan.getPlanYear(), BudgetCalculator.money(plan.getMonthlyIncome()),
                plan.getNeedsPercent(), plan.getWantsPercent(), plan.getSavingsPercent(),
                BudgetCalculator.money(plan.getWeeklyLimit()),
                BudgetCalculator.percentOf(plan.getMonthlyIncome(), plan.getNeedsPercent()),
                BudgetCalculator.percentOf(plan.getMonthlyIncome(), plan.getWantsPercent()),
                BudgetCalculator.percentOf(plan.getMonthlyIncome(), plan.getSavingsPercent()),
                currency
        );
    }


    private void validateTimezone(String timezone) {
        try {
            ZoneId.of(timezone);
        } catch (DateTimeException exception) {
            throw ApiException.badRequest("INVALID_TIMEZONE", "Timezone must be a valid IANA timezone identifier.");
        }
    }

    private FinancialSettings requireSettings(UUID userId) {
        return settingsRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("FINANCIAL_SETTINGS_NOT_FOUND", "Financial settings were not found."));
    }
}
