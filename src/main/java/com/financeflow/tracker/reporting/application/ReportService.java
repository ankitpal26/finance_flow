package com.financeflow.tracker.reporting.application;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.financial.api.FinancialDtos.BudgetPlan;
import com.financeflow.tracker.financial.application.BudgetCalculator;
import com.financeflow.tracker.financial.application.FinancialPlanService;
import com.financeflow.tracker.reporting.api.ReportDtos.BudgetLine;
import com.financeflow.tracker.reporting.api.ReportDtos.BudgetScore;
import com.financeflow.tracker.reporting.api.ReportDtos.CalendarDay;
import com.financeflow.tracker.reporting.api.ReportDtos.CategorySpend;
import com.financeflow.tracker.reporting.api.ReportDtos.CategorySummaryResponse;
import com.financeflow.tracker.reporting.api.ReportDtos.DailySpend;
import com.financeflow.tracker.reporting.api.ReportDtos.DashboardResponse;
import com.financeflow.tracker.reporting.api.ReportDtos.MonthlyReportResponse;
import com.financeflow.tracker.reporting.api.ReportDtos.WeeklyReportResponse;
import com.financeflow.tracker.reporting.api.ReportDtos.WeeklySpend;
import com.financeflow.tracker.reporting.api.ReportDtos.YearlyCalendarResponse;
import com.financeflow.tracker.reporting.infrastructure.ReportQueryRepository;
import com.financeflow.tracker.reporting.infrastructure.ReportQueryRepository.Totals;
import com.financeflow.tracker.reporting.infrastructure.ReportQueryRepository.WeeklyRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ReportService {
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private final ReportQueryRepository queries;
    private final FinancialPlanService financialPlans;

    public ReportService(ReportQueryRepository queries, FinancialPlanService financialPlans) {
        this.queries = queries;
        this.financialPlans = financialPlans;
    }

    @Transactional(readOnly = true)
    public DashboardResponse dashboard(int year, int month) {
        YearMonth selected = validateMonth(year, month);
        UUID userId = CurrentUser.requireId();
        LocalDate from = selected.atDay(1);
        LocalDate to = selected.plusMonths(1).atDay(1);
        Totals totals = queries.totals(userId, from, to);
        BudgetPlan plan = financialPlans.resolveBudget(userId, year);
        LocalDate anchor = selected.equals(YearMonth.now())
                ? LocalDate.now()
                : selected.atEndOfMonth();
        LocalDate weekStart = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusWeeks(1);
        Totals weekTotals = queries.totals(userId, weekStart, weekEnd);
        BigDecimal latestWeek = weekTotals.outflow();

        return new DashboardResponse(
                selected, plan.currencyCode(), plan.monthlyIncome(), totals.outflow(),
                plan.monthlyIncome().subtract(totals.outflow()), totals.saving(), totals.transactionCount(),
                latestWeek, plan.weeklyLimit(), ratio(latestWeek, plan.weeklyLimit()),
                budgetLines(totals, plan), queries.categorySpend(userId, from, to),
                queries.recent(userId, from, to, 5)
        );
    }

    @Transactional(readOnly = true)
    public WeeklyReportResponse weekly(LocalDate from, LocalDate toExclusive,
                                       UUID categoryId, UUID paymentMethodId) {
        if (from == null || toExclusive == null) {
            YearMonth current = YearMonth.now();
            from = current.atDay(1);
            toExclusive = current.plusMonths(3).atDay(1);
        }
        validateRange(from, toExclusive, 740);
        UUID userId = CurrentUser.requireId();
        BudgetPlan plan = financialPlans.resolveBudget(userId, from.getYear());
        Map<LocalDate, BigDecimal> totals = new HashMap<>();
        for (WeeklyRow row : queries.weekly(userId, from, toExclusive, categoryId, paymentMethodId)) {
            totals.put(row.weekStart(), row.total());
        }

        LocalDate cursor = from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<WeeklySpend> weeks = new ArrayList<>();
        BigDecimal totalSpent = BigDecimal.ZERO;
        BigDecimal totalLimit = BigDecimal.ZERO;
        while (cursor.isBefore(toExclusive)) {
            LocalDate weekEnd = cursor.plusDays(6);
            BigDecimal spent = totals.getOrDefault(cursor, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            weeks.add(new WeeklySpend(cursor, weekEnd, spent, plan.weeklyLimit(),
                    ratio(spent, plan.weeklyLimit()), spent.compareTo(plan.weeklyLimit()) > 0));
            totalSpent = totalSpent.add(spent);
            totalLimit = totalLimit.add(plan.weeklyLimit());
            cursor = cursor.plusWeeks(1);
        }
        return new WeeklyReportResponse(from, toExclusive, plan.currencyCode(),
                BudgetCalculator.money(totalSpent), BudgetCalculator.money(totalLimit), weeks);
    }

    @Transactional(readOnly = true)
    public MonthlyReportResponse monthly(int year, int month) {
        YearMonth selected = validateMonth(year, month);
        UUID userId = CurrentUser.requireId();
        LocalDate from = selected.atDay(1);
        LocalDate to = selected.plusMonths(1).atDay(1);
        Totals totals = queries.totals(userId, from, to);
        BudgetPlan plan = financialPlans.resolveBudget(userId, year);
        List<DailySpend> daily = fillDaily(from, to, queries.daily(userId, from, to));
        List<WeeklyRow> weekly = queries.weekly(userId, from, to, null, null);
        BudgetScore score = score(totals, plan, weekly);
        return new MonthlyReportResponse(
                selected, plan.currencyCode(), plan.monthlyIncome(), totals.outflow(),
                plan.monthlyIncome().subtract(totals.outflow()), totals.transactionCount(),
                daily, queries.categorySpend(userId, from, to), budgetLines(totals, plan), score
        );
    }

    @Transactional(readOnly = true)
    public YearlyCalendarResponse yearlyCalendar(int year) {
        if (year < 2000 || year > 2200) {
            throw ApiException.badRequest("INVALID_YEAR", "Year must be between 2000 and 2200.");
        }
        UUID userId = CurrentUser.requireId();
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate to = from.plusYears(1);
        Map<LocalDate, CalendarDay> actual = new LinkedHashMap<>();
        queries.calendar(userId, from, to).forEach(day -> actual.put(day.date(), day));
        List<CalendarDay> days = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (LocalDate date = from; date.isBefore(to); date = date.plusDays(1)) {
            CalendarDay day = actual.getOrDefault(date,
                    new CalendarDay(date, BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), 0));
            days.add(day);
            total = total.add(day.spent()).add(day.saved());
        }
        BudgetPlan plan = financialPlans.resolveBudget(userId, year);
        return new YearlyCalendarResponse(year, plan.currencyCode(), BudgetCalculator.money(total), days);
    }

    @Transactional(readOnly = true)
    public CategorySummaryResponse categorySummary(LocalDate from, LocalDate toExclusive) {
        if (from == null || toExclusive == null) {
            YearMonth month = YearMonth.now();
            from = month.atDay(1);
            toExclusive = month.plusMonths(1).atDay(1);
        }
        validateRange(from, toExclusive, 3660);
        UUID userId = CurrentUser.requireId();
        BudgetPlan plan = financialPlans.resolveBudget(userId, from.getYear());
        return new CategorySummaryResponse(from, toExclusive, plan.currencyCode(),
                queries.categorySpend(userId, from, toExclusive));
    }

    private List<BudgetLine> budgetLines(Totals totals, BudgetPlan plan) {
        Map<BudgetBucket, BigDecimal> actual = new EnumMap<>(BudgetBucket.class);
        actual.put(BudgetBucket.NEED, totals.need());
        actual.put(BudgetBucket.WANT, totals.want());
        actual.put(BudgetBucket.SAVING, totals.saving());
        Map<BudgetBucket, BigDecimal> budget = new EnumMap<>(BudgetBucket.class);
        budget.put(BudgetBucket.NEED, plan.needsBudget());
        budget.put(BudgetBucket.WANT, plan.wantsBudget());
        budget.put(BudgetBucket.SAVING, plan.savingsTarget());
        return List.of(BudgetBucket.NEED, BudgetBucket.WANT, BudgetBucket.SAVING).stream()
                .map(bucket -> new BudgetLine(
                        bucket, actual.get(bucket), budget.get(bucket),
                        budget.get(bucket).subtract(actual.get(bucket)), ratio(actual.get(bucket), budget.get(bucket))))
                .toList();
    }

    private List<DailySpend> fillDaily(LocalDate from, LocalDate to, List<DailySpend> actual) {
        Map<LocalDate, BigDecimal> byDate = new HashMap<>();
        actual.forEach(day -> byDate.put(day.date(), day.amount()));
        List<DailySpend> result = new ArrayList<>();
        for (LocalDate date = from; date.isBefore(to); date = date.plusDays(1)) {
            result.add(new DailySpend(date, byDate.getOrDefault(date, BigDecimal.ZERO.setScale(2))));
        }
        return result;
    }

    private BudgetScore score(Totals totals, BudgetPlan plan, List<WeeklyRow> weekly) {
        List<String> passed = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        evaluate(totals.need().compareTo(plan.needsBudget()) <= 0, "NEEDS_WITHIN_BUDGET", passed, failed);
        evaluate(totals.want().compareTo(plan.wantsBudget()) <= 0, "WANTS_WITHIN_BUDGET", passed, failed);
        evaluate(totals.saving().compareTo(plan.savingsTarget()) >= 0, "SAVINGS_TARGET_REACHED", passed, failed);
        evaluate(totals.outflow().compareTo(plan.monthlyIncome()) <= 0, "OUTFLOW_WITHIN_INCOME", passed, failed);
        evaluate(weekly.stream().noneMatch(row -> row.total().compareTo(plan.weeklyLimit()) > 0),
                "WEEKLY_LIMIT_RESPECTED", passed, failed);
        return new BudgetScore(passed.size(), 5, "BUDGET_SCORE_V1", passed, failed);
    }

    private void evaluate(boolean condition, String rule, List<String> passed, List<String> failed) {
        (condition ? passed : failed).add(rule);
    }

    private BigDecimal ratio(BigDecimal actual, BigDecimal budget) {
        if (budget == null || budget.compareTo(BigDecimal.ZERO) <= 0) return BigDecimal.ZERO.setScale(2);
        return actual.multiply(ONE_HUNDRED).divide(budget, 2, RoundingMode.HALF_UP);
    }

    private YearMonth validateMonth(int year, int month) {
        try {
            Year.of(year);
            return YearMonth.of(year, month);
        } catch (RuntimeException exception) {
            throw ApiException.badRequest("INVALID_MONTH", "A valid year and month are required.");
        }
    }

    private void validateRange(LocalDate from, LocalDate toExclusive, long maxDays) {
        if (!toExclusive.isAfter(from)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "The end date must be after the start date.");
        }
        if (ChronoUnit.DAYS.between(from, toExclusive) > maxDays) {
            throw ApiException.badRequest("DATE_RANGE_TOO_LARGE", "The selected date range is too large.");
        }
    }
}
