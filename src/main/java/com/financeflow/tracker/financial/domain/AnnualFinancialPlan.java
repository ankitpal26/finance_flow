package com.financeflow.tracker.financial.domain;

import com.financeflow.tracker.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "annual_financial_plan")
public class AnnualFinancialPlan extends BaseEntity {
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "plan_year", nullable = false)
    private int planYear;

    @Column(name = "monthly_income", nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlyIncome;

    @Column(name = "needs_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal needsPercent;

    @Column(name = "wants_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal wantsPercent;

    @Column(name = "savings_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal savingsPercent;

    @Column(name = "weekly_limit", nullable = false, precision = 19, scale = 2)
    private BigDecimal weeklyLimit;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private AnnualPlanSource source;

    protected AnnualFinancialPlan() {}

    public static AnnualFinancialPlan create(UUID userId, int year, BigDecimal income,
                                             BigDecimal needs, BigDecimal wants, BigDecimal savings,
                                             BigDecimal weeklyLimit, AnnualPlanSource source) {
        AnnualFinancialPlan plan = new AnnualFinancialPlan();
        plan.userId = userId;
        plan.planYear = year;
        plan.update(income, needs, wants, savings, weeklyLimit, source);
        return plan;
    }

    public void update(BigDecimal income, BigDecimal needs, BigDecimal wants, BigDecimal savings,
                       BigDecimal weeklyLimit, AnnualPlanSource source) {
        this.monthlyIncome = income;
        this.needsPercent = needs;
        this.wantsPercent = wants;
        this.savingsPercent = savings;
        this.weeklyLimit = weeklyLimit;
        this.source = source;
    }

    public UUID getUserId() { return userId; }
    public int getPlanYear() { return planYear; }
    public BigDecimal getMonthlyIncome() { return monthlyIncome; }
    public BigDecimal getNeedsPercent() { return needsPercent; }
    public BigDecimal getWantsPercent() { return wantsPercent; }
    public BigDecimal getSavingsPercent() { return savingsPercent; }
    public BigDecimal getWeeklyLimit() { return weeklyLimit; }
    public AnnualPlanSource getSource() { return source; }
}
