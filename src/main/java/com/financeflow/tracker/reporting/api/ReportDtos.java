package com.financeflow.tracker.reporting.api;

import com.financeflow.tracker.category.domain.BudgetBucket;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

public final class ReportDtos {
    private ReportDtos() {}

    public record BudgetLine(
            BudgetBucket bucket,
            BigDecimal actual,
            BigDecimal budget,
            BigDecimal remaining,
            BigDecimal ratioPercent
    ) {}

    public record CategorySpend(
            UUID categoryId,
            String categoryName,
            String color,
            BudgetBucket budgetBucket,
            BigDecimal amount
    ) {}

    public record RecentExpense(
            UUID id,
            LocalDate expenseDate,
            String description,
            String categoryName,
            String categoryColor,
            String paymentMethod,
            BudgetBucket budgetBucket,
            BigDecimal amount,
            String currencyCode
    ) {}

    public record DashboardResponse(
            YearMonth month,
            String currencyCode,
            BigDecimal monthlyIncome,
            BigDecimal totalOutflow,
            BigDecimal remaining,
            BigDecimal saved,
            long transactionCount,
            BigDecimal latestWeekSpend,
            BigDecimal weeklyLimit,
            BigDecimal latestWeekRatioPercent,
            List<BudgetLine> budget,
            List<CategorySpend> categories,
            List<RecentExpense> recentExpenses
    ) {}

    public record WeeklySpend(
            LocalDate weekStart,
            LocalDate weekEnd,
            BigDecimal spent,
            BigDecimal weeklyLimit,
            BigDecimal ratioPercent,
            boolean overLimit
    ) {}

    public record WeeklyReportResponse(
            LocalDate from,
            LocalDate toExclusive,
            String currencyCode,
            BigDecimal totalSpent,
            BigDecimal totalLimit,
            List<WeeklySpend> weeks
    ) {}

    public record DailySpend(LocalDate date, BigDecimal amount) {}

    public record BudgetScore(
            int score,
            int maximumScore,
            String scoreVersion,
            List<String> passedRules,
            List<String> failedRules
    ) {}

    public record MonthlyReportResponse(
            YearMonth month,
            String currencyCode,
            BigDecimal monthlyIncome,
            BigDecimal totalOutflow,
            BigDecimal remaining,
            long transactionCount,
            List<DailySpend> dailySpend,
            List<CategorySpend> categories,
            List<BudgetLine> budget,
            BudgetScore score
    ) {}

    public record CalendarDay(
            LocalDate date,
            BigDecimal spent,
            BigDecimal saved,
            long transactionCount
    ) {}

    public record YearlyCalendarResponse(
            int year,
            String currencyCode,
            BigDecimal totalOutflow,
            List<CalendarDay> days
    ) {}

    public record CategorySummaryResponse(
            LocalDate from,
            LocalDate toExclusive,
            String currencyCode,
            List<CategorySpend> categories
    ) {}
}
