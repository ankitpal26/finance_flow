package com.financeflow.tracker.user.application;

import com.financeflow.tracker.audit.application.SecurityAuditService;
import com.financeflow.tracker.audit.domain.AuditResult;
import com.financeflow.tracker.category.domain.ExpenseCategoryRepository;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.expense.domain.ExpenseRepository;
import com.financeflow.tracker.financial.api.FinancialDtos.FinancialSettingsResponse;
import com.financeflow.tracker.financial.domain.FinancialSettingsRepository;
import com.financeflow.tracker.payment.domain.PaymentMethodRepository;
import com.financeflow.tracker.user.api.UserDtos.AccountExport;
import com.financeflow.tracker.user.api.UserDtos.ExportCategory;
import com.financeflow.tracker.user.api.UserDtos.ExportExpense;
import com.financeflow.tracker.user.api.UserDtos.ExportPaymentMethod;
import com.financeflow.tracker.user.api.UserDtos.ProfileResponse;
import com.financeflow.tracker.user.domain.AppUser;
import com.financeflow.tracker.user.domain.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class UserService {
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final FinancialSettingsRepository financialSettings;
    private final ExpenseCategoryRepository categories;
    private final PaymentMethodRepository paymentMethods;
    private final ExpenseRepository expenses;
    private final FindByIndexNameSessionRepository<? extends Session> sessions;
    private final SecurityAuditService audit;

    public UserService(AppUserRepository users, PasswordEncoder passwordEncoder,
                       FinancialSettingsRepository financialSettings,
                       ExpenseCategoryRepository categories,
                       PaymentMethodRepository paymentMethods,
                       ExpenseRepository expenses,
                       FindByIndexNameSessionRepository<? extends Session> sessions,
                       SecurityAuditService audit) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.financialSettings = financialSettings;
        this.categories = categories;
        this.paymentMethods = paymentMethods;
        this.expenses = expenses;
        this.sessions = sessions;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public ProfileResponse profile() {
        return ProfileResponse.from(requireCurrent());
    }

    @Transactional
    public ProfileResponse updateProfile(String displayName, RequestMetadata metadata) {
        AppUser user = requireCurrent();
        user.updateDisplayName(displayName);
        audit.record(user.getId(), "PROFILE_UPDATED", AuditResult.SUCCESS, metadata,
                "USER", user.getId().toString(), Map.of());
        return ProfileResponse.from(user);
    }

    @Transactional(readOnly = true)
    public AccountExport export() {
        AppUser user = requireCurrent();
        UUID userId = user.getId();
        FinancialSettingsResponse settings = financialSettings.findById(userId)
                .map(FinancialSettingsResponse::from).orElse(null);
        var exportCategories = categories.findAllByUserIdOrderBySortOrderAscNameAsc(userId).stream()
                .map(category -> new ExportCategory(
                        category.getId(), category.getName(), category.getBudgetBucket(), category.getColor(), category.isActive()))
                .toList();
        var exportPayments = paymentMethods.findAllByUserIdOrderBySortOrderAscNameAsc(userId).stream()
                .map(method -> new ExportPaymentMethod(
                        method.getId(), method.getName(), method.getMethodType(), method.isActive()))
                .toList();
        var exportExpenses = expenses.findAllByUserIdAndDeletedAtIsNullOrderByExpenseDateDescCreatedAtDesc(userId).stream()
                .map(expense -> new ExportExpense(
                        expense.getId(), expense.getExpenseDate(), expense.getDescription(), expense.getCategoryId(),
                        expense.getPaymentMethodId(), expense.getBucketSnapshot(), expense.getAmount(),
                        expense.getCurrencyCode(), expense.getNotes(), expense.getCreatedAt()))
                .toList();
        return new AccountExport(Instant.now(), ProfileResponse.from(user), settings,
                exportCategories, exportPayments, exportExpenses);
    }

    @Transactional
    public void requestDeletion(String password, RequestMetadata metadata) {
        AppUser user = requireCurrent();
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw ApiException.badRequest("PASSWORD_INVALID", "Password is incorrect.");
        }
        user.requestDeletion();
        sessions.findByPrincipalName(user.getEmailNormalized()).keySet().forEach(sessions::deleteById);
        audit.record(user.getId(), "ACCOUNT_DELETION_REQUESTED", AuditResult.SUCCESS, metadata,
                "USER", user.getId().toString(), Map.of());
    }

    private AppUser requireCurrent() {
        return users.findById(CurrentUser.requireId())
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User was not found."));
    }
}
