package com.financeflow.tracker.financial.application;

import com.financeflow.tracker.financial.api.FinancialDtos.BudgetPlan;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BudgetCalculatorTest {
    @Test
    void reproducesWorkbookBudgetFor2026() {
        BudgetPlan plan = BudgetCalculator.calculate(
                2026,
                2026,
                new BigDecimal("45800"),
                new BigDecimal("10"),
                new BigDecimal("50"),
                new BigDecimal("30"),
                new BigDecimal("20"),
                new BigDecimal("2000"),
                "INR"
        );

        assertThat(plan.monthlyIncome()).isEqualByComparingTo("45800.00");
        assertThat(plan.needsBudget()).isEqualByComparingTo("22900.00");
        assertThat(plan.wantsBudget()).isEqualByComparingTo("13740.00");
        assertThat(plan.savingsTarget()).isEqualByComparingTo("9160.00");
        assertThat(plan.weeklyLimit()).isEqualByComparingTo("2000.00");
    }

    @Test
    void compoundsAnnualGrowthWithMoneyRounding() {
        BudgetPlan plan = BudgetCalculator.calculate(
                2027,
                2026,
                new BigDecimal("45800"),
                new BigDecimal("10"),
                new BigDecimal("50"),
                new BigDecimal("30"),
                new BigDecimal("20"),
                new BigDecimal("2000"),
                "INR"
        );

        assertThat(plan.monthlyIncome()).isEqualByComparingTo("50380.00");
    }

    @Test
    void rejectsAllocationThatDoesNotTotalOneHundred() {
        assertThatThrownBy(() -> BudgetCalculator.validatePercentages(
                new BigDecimal("50"), new BigDecimal("40"), new BigDecimal("20")))
                .hasMessageContaining("must total 100");
    }
}
