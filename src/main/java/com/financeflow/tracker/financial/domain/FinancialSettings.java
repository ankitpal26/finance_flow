package com.financeflow.tracker.financial.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_financial_setting")
public class FinancialSettings {
    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "base_year", nullable = false)
    private int baseYear;

    @Column(name = "base_monthly_income", nullable = false, precision = 19, scale = 2)
    private BigDecimal baseMonthlyIncome;

    @Column(name = "annual_growth_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal annualGrowthPercent;

    @Column(name = "needs_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal needsPercent;

    @Column(name = "wants_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal wantsPercent;

    @Column(name = "savings_percent", nullable = false, precision = 7, scale = 4)
    private BigDecimal savingsPercent;

    @Column(name = "weekly_limit", nullable = false, precision = 19, scale = 2)
    private BigDecimal weeklyLimit;

    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Column(nullable = false, length = 80)
    private String timezone;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected FinancialSettings() {}

    public static FinancialSettings defaults(UUID userId, int baseYear) {
        return create(userId, baseYear, BigDecimal.ZERO, BigDecimal.TEN,
                new BigDecimal("50"), new BigDecimal("30"), new BigDecimal("20"),
                BigDecimal.ZERO, "INR", "Asia/Kolkata");
    }

    public static FinancialSettings workbookDefaults(UUID userId) {
        return create(userId, 2026, new BigDecimal("45800.00"), BigDecimal.TEN,
                new BigDecimal("50"), new BigDecimal("30"), new BigDecimal("20"),
                new BigDecimal("2000.00"), "INR", "Asia/Kolkata");
    }

    private static FinancialSettings create(UUID userId, int baseYear, BigDecimal income, BigDecimal growth,
                                            BigDecimal needs, BigDecimal wants, BigDecimal savings,
                                            BigDecimal weeklyLimit, String currency, String timezone) {
        FinancialSettings settings = new FinancialSettings();
        settings.userId = userId;
        settings.update(baseYear, income, growth, needs, wants, savings, weeklyLimit, currency, timezone);
        return settings;
    }

    public void update(int baseYear, BigDecimal income, BigDecimal growth,
                       BigDecimal needs, BigDecimal wants, BigDecimal savings,
                       BigDecimal weeklyLimit, String currency, String timezone) {
        this.baseYear = baseYear;
        this.baseMonthlyIncome = income;
        this.annualGrowthPercent = growth;
        this.needsPercent = needs;
        this.wantsPercent = wants;
        this.savingsPercent = savings;
        this.weeklyLimit = weeklyLimit;
        this.currencyCode = currency.toUpperCase();
        this.timezone = timezone;
    }

    public UUID getUserId() { return userId; }
    public int getBaseYear() { return baseYear; }
    public BigDecimal getBaseMonthlyIncome() { return baseMonthlyIncome; }
    public BigDecimal getAnnualGrowthPercent() { return annualGrowthPercent; }
    public BigDecimal getNeedsPercent() { return needsPercent; }
    public BigDecimal getWantsPercent() { return wantsPercent; }
    public BigDecimal getSavingsPercent() { return savingsPercent; }
    public BigDecimal getWeeklyLimit() { return weeklyLimit; }
    public String getCurrencyCode() { return currencyCode; }
    public String getTimezone() { return timezone; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
}
