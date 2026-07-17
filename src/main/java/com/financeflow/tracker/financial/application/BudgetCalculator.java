package com.financeflow.tracker.financial.application;

import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.financial.api.FinancialDtos.BudgetPlan;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public final class BudgetCalculator {
    private static final MathContext MC = MathContext.DECIMAL128;
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private BudgetCalculator() {}

    public static void validatePercentages(BigDecimal needs, BigDecimal wants, BigDecimal savings) {
        if (needs.add(wants).add(savings).compareTo(ONE_HUNDRED) != 0) {
            throw ApiException.badRequest("INVALID_BUDGET_PERCENTAGES", "Need, want, and saving percentages must total 100.");
        }
    }

    public static BudgetPlan calculate(int year, int baseYear, BigDecimal baseIncome, BigDecimal growthPercent,
                                       BigDecimal needs, BigDecimal wants, BigDecimal savings,
                                       BigDecimal weeklyLimit, String currencyCode) {
        validatePercentages(needs, wants, savings);
        BigDecimal base = BigDecimal.ONE.add(growthPercent.divide(ONE_HUNDRED, MC), MC);
        int years = year - baseYear;
        BigDecimal factor = years >= 0 ? base.pow(years, MC) : BigDecimal.ONE.divide(base.pow(-years, MC), MC);
        BigDecimal income = money(baseIncome.multiply(factor, MC));
        return new BudgetPlan(
                year, income, needs, wants, savings, money(weeklyLimit),
                percentOf(income, needs), percentOf(income, wants), percentOf(income, savings),
                currencyCode.toUpperCase()
        );
    }

    public static BigDecimal percentOf(BigDecimal amount, BigDecimal percent) {
        return money(amount.multiply(percent, MC).divide(ONE_HUNDRED, MC));
    }

    public static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
