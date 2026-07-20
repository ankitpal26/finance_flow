package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.financial.api.FinancialDtos.BudgetPlan;
import com.financeflow.tracker.financial.application.FinancialPlanService;
import com.financeflow.tracker.reporting.infrastructure.ReportQueryRepository;
import com.financeflow.tracker.reporting.infrastructure.ReportQueryRepository.Totals;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

@Service
public class BudgetAlertService {
    private static final List<Integer> THRESHOLDS = List.of(80, 100);
    private final ReportQueryRepository reports;
    private final FinancialPlanService financialPlans;
    private final NotificationOutboxService outbox;

    public BudgetAlertService(ReportQueryRepository reports, FinancialPlanService financialPlans,
                              NotificationOutboxService outbox) {
        this.reports = reports;
        this.financialPlans = financialPlans;
        this.outbox = outbox;
    }

    public void evaluateExpenseChange(UUID userId, ExpenseSpendSnapshot before, ExpenseSpendSnapshot after) {
        if (after == null) return;
        YearMonth month = YearMonth.from(after.date());
        BigDecimal current = currentAmount(userId, month, after.bucket());
        BigDecimal previous = current.subtract(after.amount());
        if (before != null && YearMonth.from(before.date()).equals(month) && before.bucket() == after.bucket()) {
            previous = previous.add(before.amount());
        }
        evaluateCrossing(userId, month, after.bucket(), previous, current);
    }

    public void evaluateCurrentSpend(UUID userId, LocalDate date, BudgetBucket bucket) {
        YearMonth month = YearMonth.from(date);
        BigDecimal current = currentAmount(userId, month, bucket);
        evaluateCrossing(userId, month, bucket, BigDecimal.ZERO, current);
    }

    private void evaluateCrossing(UUID userId, YearMonth month, BudgetBucket bucket,
                                  BigDecimal previous, BigDecimal current) {
        BudgetPlan budget = financialPlans.resolveBudget(userId, month.getYear());
        BigDecimal limit = bucketBudget(budget, bucket);
        if (limit == null || limit.compareTo(BigDecimal.ZERO) <= 0) return;
        BigDecimal previousPercent = percent(previous, limit);
        BigDecimal currentPercent = percent(current, limit);
        for (Integer threshold : THRESHOLDS) {
            BigDecimal thresholdValue = BigDecimal.valueOf(threshold);
            if (previousPercent.compareTo(thresholdValue) < 0 && currentPercent.compareTo(thresholdValue) >= 0) {
                outbox.enqueueBudgetAlert(userId, month, bucket, threshold);
            }
        }
    }

    private BigDecimal currentAmount(UUID userId, YearMonth month, BudgetBucket bucket) {
        Totals totals = reports.totals(userId, month.atDay(1), month.plusMonths(1).atDay(1));
        return switch (bucket) {
            case NEED -> totals.need();
            case WANT -> totals.want();
            case SAVING -> totals.saving();
        };
    }

    private BigDecimal bucketBudget(BudgetPlan budget, BudgetBucket bucket) {
        return switch (bucket) {
            case NEED -> budget.needsBudget();
            case WANT -> budget.wantsBudget();
            case SAVING -> budget.savingsTarget();
        };
    }

    private BigDecimal percent(BigDecimal value, BigDecimal limit) {
        return value.multiply(new BigDecimal("100")).divide(limit, 2, RoundingMode.HALF_UP);
    }

    public record ExpenseSpendSnapshot(LocalDate date, BudgetBucket bucket, BigDecimal amount) {}
}
