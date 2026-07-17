package com.financeflow.tracker.setup.application;

import com.financeflow.tracker.category.api.CategoryDtos.CategoryResponse;
import com.financeflow.tracker.category.application.CategoryService;
import com.financeflow.tracker.financial.api.FinancialDtos.AnnualPlanResponse;
import com.financeflow.tracker.financial.api.FinancialDtos.FinancialSettingsResponse;
import com.financeflow.tracker.financial.application.FinancialPlanService;
import com.financeflow.tracker.payment.api.PaymentMethodDtos.PaymentMethodResponse;
import com.financeflow.tracker.payment.application.PaymentMethodService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SetupService {
    private final FinancialPlanService financialPlans;
    private final CategoryService categories;
    private final PaymentMethodService paymentMethods;

    public SetupService(FinancialPlanService financialPlans, CategoryService categories,
                        PaymentMethodService paymentMethods) {
        this.financialPlans = financialPlans;
        this.categories = categories;
        this.paymentMethods = paymentMethods;
    }

    public SetupResponse get() {
        FinancialSettingsResponse settings = financialPlans.getSettings();
        List<AnnualPlanResponse> projection = financialPlans.project(settings.baseYear(), 5);
        return new SetupResponse(settings, projection, categories.list(false), paymentMethods.list(false));
    }

    public record SetupResponse(
            FinancialSettingsResponse financialSettings,
            List<AnnualPlanResponse> annualPlans,
            List<CategoryResponse> categories,
            List<PaymentMethodResponse> paymentMethods
    ) {}
}
