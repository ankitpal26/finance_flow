package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.audit.domain.SecurityAuditEvent;
import com.financeflow.tracker.audit.domain.SecurityAuditEventRepository;
import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.financial.api.FinancialDtos.BudgetPlan;
import com.financeflow.tracker.financial.application.FinancialPlanService;
import com.financeflow.tracker.notification.domain.NotificationType;
import com.financeflow.tracker.notification.whatsapp.WhatsAppTemplateKey;
import com.financeflow.tracker.notification.whatsapp.WhatsAppTemplateResolver;
import com.financeflow.tracker.reporting.infrastructure.ReportQueryRepository;
import com.financeflow.tracker.reporting.infrastructure.ReportQueryRepository.Totals;
import com.financeflow.tracker.statementimport.domain.StatementImportBatch;
import com.financeflow.tracker.statementimport.infrastructure.StatementImportBatchRepository;
import com.financeflow.tracker.user.domain.AppUser;
import com.financeflow.tracker.user.domain.AppUserRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Component
public class WhatsAppMessageRenderer {
    private final AppUserRepository users;
    private final ReportQueryRepository reports;
    private final FinancialPlanService financialPlans;
    private final StatementImportBatchRepository imports;
    private final SecurityAuditEventRepository auditEvents;
    private final WhatsAppTemplateResolver templateResolver;

    public WhatsAppMessageRenderer(AppUserRepository users, ReportQueryRepository reports,
                                   FinancialPlanService financialPlans, StatementImportBatchRepository imports,
                                   SecurityAuditEventRepository auditEvents,
                                   WhatsAppTemplateResolver templateResolver) {
        this.users = users;
        this.reports = reports;
        this.financialPlans = financialPlans;
        this.imports = imports;
        this.auditEvents = auditEvents;
        this.templateResolver = templateResolver;
    }

    public WhatsAppRenderedMessage render(WhatsAppOutboxPayload payload, String timezone) {
        AppUser user = users.findById(payload.userId())
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User was not found."));
        WhatsAppTemplateKey templateKey = templateResolver.templateKey(payload.notificationType());
        return switch (payload.notificationType()) {
            case TEST_WHATSAPP -> test(templateKey, user);
            case DAILY_EXPENSE_SUMMARY -> daily(templateKey, user, payload.businessDate(), timezone);
            case WEEKLY_EXPENSE_SUMMARY -> weekly(templateKey, user, payload.weekStart());
            case BUDGET_THRESHOLD_ALERT -> budget(templateKey, payload.userId(), payload.yearMonth(),
                    payload.budgetBucket(), payload.threshold());
            case IMPORT_REVIEW_READY -> importReview(templateKey, payload.userId(), payload.importId());
            case SECURITY_LOGIN_ALERT, PASSWORD_CHANGED_ALERT -> security(templateKey, payload);
        };
    }

    private WhatsAppRenderedMessage test(WhatsAppTemplateKey key, AppUser user) {
        Map<String, String> vars = vars(user.getDisplayName());
        return new WhatsAppRenderedMessage(key,
                "Hi " + user.getDisplayName() + ", this is a Finance Flow WhatsApp test notification.",
                vars);
    }

    private WhatsAppRenderedMessage daily(WhatsAppTemplateKey key, AppUser user, LocalDate date, String timezone) {
        LocalDate businessDate = date == null ? LocalDate.now(ZoneId.of(timezone)) : date;
        Totals daily = reports.totals(user.getId(), businessDate, businessDate.plusDays(1));
        LocalDate monthStart = businessDate.withDayOfMonth(1);
        Totals monthly = reports.totals(user.getId(), monthStart, monthStart.plusMonths(1));
        BudgetPlan plan = financialPlans.resolveBudget(user.getId(), businessDate.getYear());
        String currency = plan.currencyCode() + " ";
        BigDecimal monthlySpent = monthly.spent();
        BigDecimal remaining = plan.monthlyIncome().subtract(monthlySpent);
        Map<String, String> vars = vars(user.getDisplayName(), businessDate.toString(),
                money(currency, daily.spent()), Long.toString(daily.transactionCount()),
                money(currency, monthlySpent), money(currency, remaining));
        String body = "Hi " + user.getDisplayName() + ",\n\n"
                + "Your Finance Flow summary for " + businessDate + ":\n\n"
                + "Amount spent: " + money(currency, daily.spent()) + "\n"
                + "Transactions: " + daily.transactionCount() + "\n"
                + "Monthly spending: " + money(currency, monthlySpent) + "\n"
                + "Remaining monthly budget: " + money(currency, remaining) + "\n\n"
                + "Open Finance Flow for details.";
        return new WhatsAppRenderedMessage(key, body, vars);
    }

    private WhatsAppRenderedMessage weekly(WhatsAppTemplateKey key, AppUser user, LocalDate weekStart) {
        LocalDate start = weekStart == null ? LocalDate.now().minusDays(6) : weekStart;
        LocalDate endExclusive = start.plusDays(7);
        Totals totals = reports.totals(user.getId(), start, endExclusive);
        BudgetPlan plan = financialPlans.resolveBudget(user.getId(), start.getYear());
        String currency = plan.currencyCode() + " ";
        BigDecimal ratio = percent(totals.spent(), plan.weeklyLimit());
        String range = start + " to " + endExclusive.minusDays(1);
        Map<String, String> vars = vars(user.getDisplayName(), range, money(currency, totals.spent()),
                money(currency, plan.weeklyLimit()), ratio.toPlainString() + "%",
                Long.toString(totals.transactionCount()));
        String body = "Hi " + user.getDisplayName() + ",\n\n"
                + "Your Finance Flow week " + range + ":\n\n"
                + "Total spent: " + money(currency, totals.spent()) + "\n"
                + "Weekly limit: " + money(currency, plan.weeklyLimit()) + "\n"
                + "Used: " + ratio.toPlainString() + "%\n"
                + "Transactions: " + totals.transactionCount() + "\n\n"
                + "Open Finance Flow for details.";
        return new WhatsAppRenderedMessage(key, body, vars);
    }

    private WhatsAppRenderedMessage budget(WhatsAppTemplateKey key, UUID userId, java.time.YearMonth month,
                                           BudgetBucket bucket, Integer threshold) {
        java.time.YearMonth selected = month == null ? java.time.YearMonth.now() : month;
        BudgetBucket selectedBucket = bucket == null ? BudgetBucket.NEED : bucket;
        BudgetPlan plan = financialPlans.resolveBudget(userId, selected.getYear());
        Totals totals = reports.totals(userId, selected.atDay(1), selected.plusMonths(1).atDay(1));
        BigDecimal spent = bucketAmount(totals, selectedBucket);
        BigDecimal budget = bucketBudget(plan, selectedBucket);
        String currency = plan.currencyCode() + " ";
        String thresholdValue = (threshold == null ? 80 : threshold) + "%";
        Map<String, String> vars = vars(selectedBucket.name(), thresholdValue, money(currency, spent), money(currency, budget));
        String body = "Finance Flow budget alert:\n\n"
                + "Budget type: " + selectedBucket.name() + "\n"
                + "Threshold: " + thresholdValue + "\n"
                + "Amount spent: " + money(currency, spent) + "\n"
                + "Budget amount: " + money(currency, budget) + "\n\n"
                + "Open Finance Flow for details.";
        return new WhatsAppRenderedMessage(key, body, vars);
    }

    private WhatsAppRenderedMessage importReview(WhatsAppTemplateKey key, UUID userId, UUID importId) {
        StatementImportBatch batch = imports.findByIdAndUserId(importId, userId)
                .orElseThrow(() -> ApiException.notFound("IMPORT_NOT_FOUND", "Import was not found."));
        int reviewRows = batch.getInvalidRows() + batch.getDuplicateRows();
        Map<String, String> vars = vars("Import ready", Integer.toString(batch.getTotalRows()),
                Integer.toString(reviewRows), Integer.toString(batch.getDuplicateRows()));
        String body = "Finance Flow import ready:\n\n"
                + "Total rows: " + batch.getTotalRows() + "\n"
                + "Rows needing review: " + reviewRows + "\n"
                + "Possible duplicates: " + batch.getDuplicateRows() + "\n\n"
                + "Open Finance Flow to review.";
        return new WhatsAppRenderedMessage(key, body, vars);
    }

    private WhatsAppRenderedMessage security(WhatsAppTemplateKey key, WhatsAppOutboxPayload payload) {
        SecurityAuditEvent event = auditEvents.findById(payload.securityAuditEventId())
                .orElseThrow(() -> ApiException.notFound("AUDIT_EVENT_NOT_FOUND", "Audit event was not found."));
        String label = payload.notificationType() == NotificationType.SECURITY_LOGIN_ALERT
                ? "New login" : "Password change";
        String time = DateTimeFormatter.ISO_INSTANT.format(event.getCreatedAt());
        String device = deviceLabel(event.getUserAgent());
        Map<String, String> vars = vars(label, time, device);
        String body = "Finance Flow security alert:\n\n"
                + label + "\n"
                + "Time: " + time + "\n"
                + "Device: " + device + "\n\n"
                + "If this was not you, change your password.";
        return new WhatsAppRenderedMessage(key, body, vars);
    }

    private BigDecimal bucketAmount(Totals totals, BudgetBucket bucket) {
        return switch (bucket) {
            case NEED -> totals.need();
            case WANT -> totals.want();
            case SAVING -> totals.saving();
        };
    }

    private BigDecimal bucketBudget(BudgetPlan plan, BudgetBucket bucket) {
        return switch (bucket) {
            case NEED -> plan.needsBudget();
            case WANT -> plan.wantsBudget();
            case SAVING -> plan.savingsTarget();
        };
    }

    private BigDecimal percent(BigDecimal value, BigDecimal total) {
        if (total == null || total.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return value.multiply(new BigDecimal("100")).divide(total, 2, RoundingMode.HALF_UP);
    }

    private String money(String currency, BigDecimal amount) {
        return currency + amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String deviceLabel(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) return "Unknown browser";
        String value = userAgent.toLowerCase(Locale.ROOT);
        String browser = value.contains("edg/") ? "Edge"
                : value.contains("chrome/") ? "Chrome"
                : value.contains("firefox/") ? "Firefox"
                : value.contains("safari/") ? "Safari"
                : "Browser";
        String device = value.contains("mobile") || value.contains("android") || value.contains("iphone")
                ? "mobile" : "desktop";
        return browser + " on " + device;
    }

    private Map<String, String> vars(String... values) {
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i++) {
            result.put(Integer.toString(i + 1), values[i] == null ? "" : values[i]);
        }
        return result;
    }
}
