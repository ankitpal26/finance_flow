package com.financeflow.tracker.expense.application;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.category.domain.ExpenseCategory;
import com.financeflow.tracker.category.domain.ExpenseCategoryRepository;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.common.web.PageResponse;
import com.financeflow.tracker.expense.api.ExpenseDtos.BulkExpenseRequest;
import com.financeflow.tracker.expense.api.ExpenseDtos.CreateExpenseRequest;
import com.financeflow.tracker.expense.api.ExpenseDtos.ExpenseResponse;
import com.financeflow.tracker.expense.api.ExpenseDtos.UpdateExpenseRequest;
import com.financeflow.tracker.expense.domain.Expense;
import com.financeflow.tracker.expense.domain.ExpenseRepository;
import com.financeflow.tracker.expense.domain.ExpenseSource;
import com.financeflow.tracker.expense.domain.ExpenseSpecifications;
import com.financeflow.tracker.financial.application.BudgetCalculator;
import com.financeflow.tracker.financial.domain.FinancialSettingsRepository;
import com.financeflow.tracker.notification.application.BudgetAlertService;
import com.financeflow.tracker.notification.application.BudgetAlertService.ExpenseSpendSnapshot;
import com.financeflow.tracker.payment.domain.PaymentMethod;
import com.financeflow.tracker.payment.domain.PaymentMethodRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ExpenseService {
    private static final Set<String> SORT_FIELDS = Set.of("expenseDate", "amount", "description", "createdAt", "updatedAt");
    private final ExpenseRepository expenses;
    private final ExpenseCategoryRepository categories;
    private final PaymentMethodRepository paymentMethods;
    private final FinancialSettingsRepository financialSettings;
    private final BudgetAlertService budgetAlerts;

    public ExpenseService(ExpenseRepository expenses, ExpenseCategoryRepository categories,
                          PaymentMethodRepository paymentMethods, FinancialSettingsRepository financialSettings,
                          BudgetAlertService budgetAlerts) {
        this.expenses = expenses;
        this.categories = categories;
        this.paymentMethods = paymentMethods;
        this.financialSettings = financialSettings;
        this.budgetAlerts = budgetAlerts;
    }

    @Transactional(readOnly = true)
    public PageResponse<ExpenseResponse> list(
            LocalDate from, LocalDate toExclusive, UUID categoryId, UUID paymentMethodId,
            BudgetBucket bucket, String query, int page, int size, String sortBy, String direction) {
        validateRange(from, toExclusive);
        UUID userId = CurrentUser.requireId();
        int safeSize = Math.min(Math.max(size, 1), 100);
        String safeSort = SORT_FIELDS.contains(sortBy) ? sortBy : "expenseDate";
        Sort.Direction safeDirection = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(safeDirection, safeSort).and(Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<Expense> specification = Specification.where(ExpenseSpecifications.visibleTo(userId))
                .and(ExpenseSpecifications.from(from))
                .and(ExpenseSpecifications.toExclusive(toExclusive))
                .and(ExpenseSpecifications.category(categoryId))
                .and(ExpenseSpecifications.paymentMethod(paymentMethodId))
                .and(ExpenseSpecifications.bucket(bucket))
                .and(ExpenseSpecifications.search(query));

        Page<Expense> result = expenses.findAll(specification,
                PageRequest.of(Math.max(page, 0), safeSize, sort));
        Map<UUID, ExpenseCategory> categoryMap = loadCategories(result.getContent(), userId);
        Map<UUID, PaymentMethod> paymentMap = loadPaymentMethods(result.getContent(), userId);
        return new PageResponse<>(
                result.getContent().stream().map(expense -> map(expense, categoryMap, paymentMap)).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages(),
                result.isFirst(), result.isLast()
        );
    }

    @Transactional(readOnly = true)
    public ExpenseResponse get(UUID id) {
        UUID userId = CurrentUser.requireId();
        Expense expense = requireOwned(id, userId);
        return ExpenseResponse.from(expense, requireCategory(expense.getCategoryId(), userId, false),
                requirePayment(expense.getPaymentMethodId(), userId, false));
    }

    @Transactional
    public ExpenseResponse create(CreateExpenseRequest request, String idempotencyKey) {
        UUID userId = CurrentUser.requireId();
        String safeKey = normalizeKey(idempotencyKey);
        if (safeKey != null) {
            var existing = expenses.findByUserIdAndClientRequestIdAndDeletedAtIsNull(userId, safeKey);
            if (existing.isPresent()) {
                Expense expense = existing.get();
                return ExpenseResponse.from(expense, requireCategory(expense.getCategoryId(), userId, false),
                        requirePayment(expense.getPaymentMethodId(), userId, false));
            }
        }
        return createInternal(userId, request, safeKey, ExpenseSource.WEB);
    }

    @Transactional
    public List<ExpenseResponse> createBulk(BulkExpenseRequest request, String idempotencyKey) {
        UUID userId = CurrentUser.requireId();
        String baseKey = normalizeKey(idempotencyKey);
        List<ExpenseResponse> result = new ArrayList<>();
        for (int index = 0; index < request.expenses().size(); index++) {
            String itemKey = baseKey == null ? null : baseKey + ':' + index;
            CreateExpenseRequest item = request.expenses().get(index);
            var existing = itemKey == null ? java.util.Optional.<Expense>empty()
                    : expenses.findByUserIdAndClientRequestIdAndDeletedAtIsNull(userId, itemKey);
            result.add(existing
                    .map(expense -> ExpenseResponse.from(expense,
                            requireCategory(expense.getCategoryId(), userId, false),
                            requirePayment(expense.getPaymentMethodId(), userId, false)))
                    .orElseGet(() -> createInternal(userId, item, itemKey, ExpenseSource.API)));
        }
        return result;
    }

    @Transactional
    public ExpenseResponse update(UUID id, UpdateExpenseRequest request) {
        UUID userId = CurrentUser.requireId();
        Expense expense = requireOwned(id, userId);
        if (expense.getVersion() != request.version()) {
            throw ApiException.conflict("VERSION_CONFLICT", "The expense has changed. Reload and try again.");
        }
        ExpenseSpendSnapshot before = snapshot(expense);
        ExpenseCategory category = requireCategory(request.categoryId(), userId, true);
        PaymentMethod paymentMethod = requirePayment(request.paymentMethodId(), userId, true);
        expense.update(request.expenseDate(), request.description(), category.getId(), paymentMethod.getId(),
                category.getBudgetBucket(), BudgetCalculator.money(request.amount()), request.notes());
        expenses.flush();
        budgetAlerts.evaluateExpenseChange(userId, before, snapshot(expense));
        return ExpenseResponse.from(expense, category, paymentMethod);
    }

    @Transactional
    public void delete(UUID id) {
        UUID userId = CurrentUser.requireId();
        Expense expense = requireOwned(id, userId);
        ExpenseSpendSnapshot before = snapshot(expense);
        expense.softDelete();
        expenses.flush();
        budgetAlerts.evaluateExpenseChange(userId, before, null);
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(LocalDate from, LocalDate toExclusive) {
        validateRange(from, toExclusive);
        UUID userId = CurrentUser.requireId();
        Specification<Expense> specification = Specification.where(ExpenseSpecifications.visibleTo(userId))
                .and(ExpenseSpecifications.from(from))
                .and(ExpenseSpecifications.toExclusive(toExclusive));
        List<Expense> result = expenses.findAll(specification, Sort.by("expenseDate").ascending());
        Map<UUID, ExpenseCategory> categoryMap = loadCategories(result, userId);
        Map<UUID, PaymentMethod> paymentMap = loadPaymentMethods(result, userId);
        StringBuilder csv = new StringBuilder("Date,Description,Category,Type,Amount,Currency,Payment Method,Notes\n");
        for (Expense expense : result) {
            ExpenseCategory category = categoryMap.get(expense.getCategoryId());
            PaymentMethod payment = paymentMap.get(expense.getPaymentMethodId());
            appendCsv(csv, expense.getExpenseDate().toString());
            appendCsv(csv, safeSpreadsheetText(expense.getDescription()));
            appendCsv(csv, category == null ? "" : safeSpreadsheetText(category.getName()));
            appendCsv(csv, expense.getBucketSnapshot().name());
            appendCsv(csv, expense.getAmount().toPlainString());
            appendCsv(csv, expense.getCurrencyCode());
            appendCsv(csv, payment == null ? "" : safeSpreadsheetText(payment.getName()));
            appendCsv(csv, safeSpreadsheetText(expense.getNotes()));
            csv.setLength(csv.length() - 1);
            csv.append('\n');
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Transactional(readOnly = true)
    public List<Expense> allForCurrentUser() {
        return expenses.findAllByUserIdAndDeletedAtIsNullOrderByExpenseDateDescCreatedAtDesc(CurrentUser.requireId());
    }

    private ExpenseResponse createInternal(UUID userId, CreateExpenseRequest request,
                                           String idempotencyKey, ExpenseSource source) {
        ExpenseCategory category = requireCategory(request.categoryId(), userId, true);
        PaymentMethod paymentMethod = requirePayment(request.paymentMethodId(), userId, true);
        String currency = financialSettings.findById(userId)
                .orElseThrow(() -> ApiException.notFound("FINANCIAL_SETTINGS_NOT_FOUND", "Financial settings were not found."))
                .getCurrencyCode();
        Expense expense = Expense.create(
                userId, request.expenseDate(), request.description(), category.getId(), paymentMethod.getId(),
                category.getBudgetBucket(), BudgetCalculator.money(request.amount()), currency,
                request.notes(), source, idempotencyKey);
        Expense saved = expenses.save(expense);
        expenses.flush();
        budgetAlerts.evaluateExpenseChange(userId, null, snapshot(saved));
        return ExpenseResponse.from(saved, category, paymentMethod);
    }

    private ExpenseSpendSnapshot snapshot(Expense expense) {
        return new ExpenseSpendSnapshot(expense.getExpenseDate(), expense.getBucketSnapshot(), expense.getAmount());
    }

    private Expense requireOwned(UUID id, UUID userId) {
        return expenses.findByIdAndUserIdAndDeletedAtIsNull(id, userId)
                .orElseThrow(() -> ApiException.notFound("EXPENSE_NOT_FOUND", "Expense was not found."));
    }

    private ExpenseCategory requireCategory(UUID id, UUID userId, boolean requireActive) {
        ExpenseCategory category = categories.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("CATEGORY_NOT_FOUND", "Category was not found."));
        if (requireActive && !category.isActive()) {
            throw ApiException.unprocessable("CATEGORY_INACTIVE", "Choose an active category.");
        }
        return category;
    }

    private PaymentMethod requirePayment(UUID id, UUID userId, boolean requireActive) {
        PaymentMethod method = paymentMethods.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("PAYMENT_METHOD_NOT_FOUND", "Payment method was not found."));
        if (requireActive && !method.isActive()) {
            throw ApiException.unprocessable("PAYMENT_METHOD_INACTIVE", "Choose an active payment method.");
        }
        return method;
    }

    private Map<UUID, ExpenseCategory> loadCategories(List<Expense> result, UUID userId) {
        Set<UUID> ids = new LinkedHashSet<>();
        result.forEach(expense -> ids.add(expense.getCategoryId()));
        Map<UUID, ExpenseCategory> map = new HashMap<>();
        categories.findAllById(ids).stream()
                .filter(category -> category.getUserId().equals(userId))
                .forEach(category -> map.put(category.getId(), category));
        return map;
    }

    private Map<UUID, PaymentMethod> loadPaymentMethods(List<Expense> result, UUID userId) {
        Set<UUID> ids = new LinkedHashSet<>();
        result.forEach(expense -> ids.add(expense.getPaymentMethodId()));
        Map<UUID, PaymentMethod> map = new HashMap<>();
        paymentMethods.findAllById(ids).stream()
                .filter(method -> method.getUserId().equals(userId))
                .forEach(method -> map.put(method.getId(), method));
        return map;
    }

    private ExpenseResponse map(Expense expense, Map<UUID, ExpenseCategory> categoryMap,
                                Map<UUID, PaymentMethod> paymentMap) {
        ExpenseCategory category = categoryMap.get(expense.getCategoryId());
        PaymentMethod payment = paymentMap.get(expense.getPaymentMethodId());
        if (category == null || payment == null) {
            throw new IllegalStateException("Expense lookup reference is missing");
        }
        return ExpenseResponse.from(expense, category, payment);
    }

    private void validateRange(LocalDate from, LocalDate toExclusive) {
        if (from != null && toExclusive != null) {
            if (!toExclusive.isAfter(from)) {
                throw ApiException.badRequest("INVALID_DATE_RANGE", "The end date must be after the start date.");
            }
            if (ChronoUnit.DAYS.between(from, toExclusive) > 3660) {
                throw ApiException.badRequest("DATE_RANGE_TOO_LARGE", "The date range cannot exceed ten years.");
            }
        }
    }

    private String normalizeKey(String value) {
        if (value == null || value.isBlank()) return null;
        String key = value.strip();
        if (key.length() > 100) {
            throw ApiException.badRequest("IDEMPOTENCY_KEY_TOO_LONG", "Idempotency-Key cannot exceed 100 characters.");
        }
        return key;
    }

    private void appendCsv(StringBuilder csv, String value) {
        String safe = value == null ? "" : value.replace("\"", "\"\"");
        csv.append('"').append(safe).append('"').append(',');
    }

    private String safeSpreadsheetText(String value) {
        if (value == null || value.isEmpty()) return "";
        char first = value.charAt(0);
        return first == '=' || first == '+' || first == '-' || first == '@' ? "'" + value : value;
    }
}
