package com.financeflow.tracker.financial.api;

import com.financeflow.tracker.financial.domain.AnnualFinancialPlan;
import com.financeflow.tracker.financial.domain.AnnualPlanSource;
import com.financeflow.tracker.financial.domain.FinancialSettings;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class FinancialDtos {
    private FinancialDtos() {}

    public record FinancialSettingsRequest(
            @Min(2000) @Max(2200) int baseYear,
            @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal baseMonthlyIncome,
            @NotNull @DecimalMin("0.00") @DecimalMax("1000.00") BigDecimal annualGrowthPercent,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal needsPercent,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal wantsPercent,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal savingsPercent,
            @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal weeklyLimit,
            @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$") String currencyCode,
            @NotBlank @Size(max = 80) String timezone
    ) {}

    public record FinancialSettingsResponse(
            int baseYear,
            BigDecimal baseMonthlyIncome,
            BigDecimal annualGrowthPercent,
            BigDecimal needsPercent,
            BigDecimal wantsPercent,
            BigDecimal savingsPercent,
            BigDecimal weeklyLimit,
            String currencyCode,
            String timezone,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static FinancialSettingsResponse from(FinancialSettings settings) {
            return new FinancialSettingsResponse(
                    settings.getBaseYear(), settings.getBaseMonthlyIncome(), settings.getAnnualGrowthPercent(),
                    settings.getNeedsPercent(), settings.getWantsPercent(), settings.getSavingsPercent(),
                    settings.getWeeklyLimit(), settings.getCurrencyCode(), settings.getTimezone(),
                    settings.getVersion(), settings.getCreatedAt(), settings.getUpdatedAt()
            );
        }
    }

    public record AnnualPlanRequest(
            @NotNull @DecimalMin("0.00") BigDecimal monthlyIncome,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal needsPercent,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal wantsPercent,
            @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal savingsPercent,
            @NotNull @DecimalMin("0.00") BigDecimal weeklyLimit
    ) {}

    public record AnnualPlanResponse(
            int planYear,
            BigDecimal monthlyIncome,
            BigDecimal needsPercent,
            BigDecimal wantsPercent,
            BigDecimal savingsPercent,
            BigDecimal weeklyLimit,
            BigDecimal needsBudget,
            BigDecimal wantsBudget,
            BigDecimal savingsTarget,
            AnnualPlanSource source,
            long version
    ) {
        public static AnnualPlanResponse from(AnnualFinancialPlan plan, BudgetPlan budget) {
            return new AnnualPlanResponse(
                    plan.getPlanYear(), plan.getMonthlyIncome(), plan.getNeedsPercent(), plan.getWantsPercent(),
                    plan.getSavingsPercent(), plan.getWeeklyLimit(), budget.needsBudget(), budget.wantsBudget(),
                    budget.savingsTarget(), plan.getSource(), plan.getVersion()
            );
        }

        public static AnnualPlanResponse projected(BudgetPlan budget) {
            return new AnnualPlanResponse(
                    budget.year(), budget.monthlyIncome(), budget.needsPercent(), budget.wantsPercent(),
                    budget.savingsPercent(), budget.weeklyLimit(), budget.needsBudget(), budget.wantsBudget(),
                    budget.savingsTarget(), AnnualPlanSource.PROJECTED, 0
            );
        }
    }

    public record BudgetPlan(
            int year,
            BigDecimal monthlyIncome,
            BigDecimal needsPercent,
            BigDecimal wantsPercent,
            BigDecimal savingsPercent,
            BigDecimal weeklyLimit,
            BigDecimal needsBudget,
            BigDecimal wantsBudget,
            BigDecimal savingsTarget,
            String currencyCode
    ) {}

    public record ProjectionResponse(List<AnnualPlanResponse> plans) {}
}
