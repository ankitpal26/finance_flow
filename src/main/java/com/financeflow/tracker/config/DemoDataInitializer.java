package com.financeflow.tracker.config;

import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.category.domain.ExpenseCategory;
import com.financeflow.tracker.category.domain.ExpenseCategoryRepository;
import com.financeflow.tracker.expense.domain.Expense;
import com.financeflow.tracker.expense.domain.ExpenseRepository;
import com.financeflow.tracker.expense.domain.ExpenseSource;
import com.financeflow.tracker.financial.application.FinancialPlanService;
import com.financeflow.tracker.payment.domain.PaymentMethod;
import com.financeflow.tracker.payment.domain.PaymentMethodRepository;
import com.financeflow.tracker.payment.domain.PaymentMethodType;
import com.financeflow.tracker.security.RlsTenantService;
import com.financeflow.tracker.user.domain.AppUser;
import com.financeflow.tracker.user.domain.AppUserRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Component
@Profile("local")
@ConditionalOnProperty(name = "app.demo.enabled", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {
    public static final String DEMO_EMAIL = "demo@financeflow.local";
    public static final String DEMO_PASSWORD = "ChangeMe123!";

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final RlsTenantService tenantService;
    private final FinancialPlanService financialPlans;
    private final ExpenseCategoryRepository categories;
    private final PaymentMethodRepository paymentMethods;
    private final ExpenseRepository expenses;

    public DemoDataInitializer(AppUserRepository users, PasswordEncoder passwordEncoder,
                               RlsTenantService tenantService, FinancialPlanService financialPlans,
                               ExpenseCategoryRepository categories, PaymentMethodRepository paymentMethods,
                               ExpenseRepository expenses) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tenantService = tenantService;
        this.financialPlans = financialPlans;
        this.categories = categories;
        this.paymentMethods = paymentMethods;
        this.expenses = expenses;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.existsByEmailNormalized(DEMO_EMAIL)) return;

        AppUser user = AppUser.pending(DEMO_EMAIL, DEMO_EMAIL,
                passwordEncoder.encode(DEMO_PASSWORD), "Demo User");
        user.verifyEmail();
        user = users.save(user);
        tenantService.apply(user.getId());
        financialPlans.createWorkbookDefaults(user.getId());

        List<ExpenseCategory> categoryList = categories.saveAll(List.of(
                ExpenseCategory.create(user.getId(), "Life Infrastructure", BudgetBucket.NEED, "#5CA786", "home", 10),
                ExpenseCategory.create(user.getId(), "Future Me", BudgetBucket.SAVING, "#9A8EC4", "piggy-bank", 20),
                ExpenseCategory.create(user.getId(), "Performance & Growth", BudgetBucket.NEED, "#6D9ECF", "trending-up", 30),
                ExpenseCategory.create(user.getId(), "Relationships & Generosity", BudgetBucket.WANT, "#DCA365", "heart", 40),
                ExpenseCategory.create(user.getId(), "Lifestyle Enjoyment", BudgetBucket.WANT, "#E79A95", "sparkles", 50)
        ));
        List<PaymentMethod> methodList = paymentMethods.saveAll(List.of(
                PaymentMethod.create(user.getId(), "Credit Card", PaymentMethodType.CREDIT_CARD, 10),
                PaymentMethod.create(user.getId(), "Debit Card", PaymentMethodType.DEBIT_CARD, 20),
                PaymentMethod.create(user.getId(), "UPI", PaymentMethodType.UPI, 30),
                PaymentMethod.create(user.getId(), "Cash", PaymentMethodType.CASH, 40),
                PaymentMethod.create(user.getId(), "Bank Transfer", PaymentMethodType.BANK_TRANSFER, 50)
        ));
        ExpenseCategory category = categoryList.get(0);
        PaymentMethod upi = methodList.get(2);
        expenses.saveAll(List.of(
                Expense.create(user.getId(), LocalDate.of(2026, 6, 1), "Provision store",
                        category.getId(), upi.getId(), category.getBudgetBucket(), new BigDecimal("28.00"),
                        "INR", null, ExpenseSource.WEB, "demo-provision"),
                Expense.create(user.getId(), LocalDate.of(2026, 6, 1), "Water",
                        category.getId(), upi.getId(), category.getBudgetBucket(), new BigDecimal("10.00"),
                        "INR", null, ExpenseSource.WEB, "demo-water"),
                Expense.create(user.getId(), LocalDate.of(2026, 6, 1), "Ankur transfer",
                        category.getId(), upi.getId(), category.getBudgetBucket(), new BigDecimal("1000.00"),
                        "INR", null, ExpenseSource.WEB, "demo-transfer")
        ));
    }
}
