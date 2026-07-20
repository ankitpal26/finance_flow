package com.financeflow.tracker.merchantrule.application;

import com.financeflow.tracker.audit.application.SecurityAuditService;
import com.financeflow.tracker.audit.domain.AuditResult;
import com.financeflow.tracker.category.domain.ExpenseCategoryRepository;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.common.web.PageResponse;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.merchantrule.api.MerchantRuleDtos.MerchantRulePatchRequest;
import com.financeflow.tracker.merchantrule.api.MerchantRuleDtos.MerchantRuleRequest;
import com.financeflow.tracker.merchantrule.api.MerchantRuleDtos.MerchantRuleResponse;
import com.financeflow.tracker.merchantrule.domain.MerchantCategoryRule;
import com.financeflow.tracker.merchantrule.infrastructure.MerchantCategoryRuleRepository;
import com.financeflow.tracker.payment.domain.PaymentMethodRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class MerchantRuleService {
    private final MerchantCategoryRuleRepository rules;
    private final ExpenseCategoryRepository categories;
    private final PaymentMethodRepository paymentMethods;
    private final SecurityAuditService audit;

    public MerchantRuleService(MerchantCategoryRuleRepository rules, ExpenseCategoryRepository categories,
                               PaymentMethodRepository paymentMethods, SecurityAuditService audit) {
        this.rules = rules;
        this.categories = categories;
        this.paymentMethods = paymentMethods;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<MerchantRuleResponse> list(int page, int size) {
        UUID userId = CurrentUser.requireId();
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(rules.findAllByUserId(userId,
                PageRequest.of(Math.max(page, 0), safeSize,
                        Sort.by("priority").ascending().and(Sort.by("createdAt").ascending())))
                .map(MerchantRuleResponse::from));
    }

    @Transactional(readOnly = true)
    public MerchantRuleResponse get(UUID id) {
        return MerchantRuleResponse.from(requireOwned(id, CurrentUser.requireId()));
    }

    @Transactional
    public MerchantRuleResponse create(MerchantRuleRequest request, RequestMetadata metadata) {
        UUID userId = CurrentUser.requireId();
        validateReferences(userId, request.categoryId(), request.paymentMethodId());
        MerchantCategoryRule rule = MerchantCategoryRule.create(userId, request.ruleName(), request.matchField(),
                request.matchType(), request.matchValue(), request.classification(), request.categoryId(),
                request.paymentMethodId(), request.paymentChannel(), request.priority());
        if (request.active() != null && !request.active()) rule.deactivate();
        try {
            rule = rules.saveAndFlush(rule);
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("MERCHANT_RULE_EXISTS", "An identical active merchant rule already exists.");
        }
        audit.record(userId, "MERCHANT_RULE_CREATED", AuditResult.SUCCESS, metadata,
                "MERCHANT_RULE", rule.getId().toString(), Map.of("matchField", rule.getMatchField().name()));
        return MerchantRuleResponse.from(rule);
    }

    @Transactional
    public MerchantRuleResponse update(UUID id, MerchantRulePatchRequest request, RequestMetadata metadata) {
        UUID userId = CurrentUser.requireId();
        MerchantCategoryRule rule = requireOwned(id, userId);
        if (rule.getVersion() != request.version()) {
            throw ApiException.conflict("VERSION_CONFLICT", "The merchant rule has changed. Reload and try again.");
        }
        UUID categoryId = request.categoryId() == null ? rule.getCategoryId() : request.categoryId();
        UUID paymentMethodId = request.paymentMethodId() == null ? rule.getPaymentMethodId() : request.paymentMethodId();
        validateReferences(userId, categoryId, paymentMethodId);
        try {
            rule.update(
                    request.ruleName() == null ? rule.getRuleName() : request.ruleName(),
                    request.matchField() == null ? rule.getMatchField() : request.matchField(),
                    request.matchType() == null ? rule.getMatchType() : request.matchType(),
                    request.matchValue() == null ? rule.getMatchValue() : request.matchValue(),
                    request.classification() == null ? rule.getClassification() : request.classification(),
                    categoryId,
                    paymentMethodId,
                    request.paymentChannel() == null ? rule.getPaymentChannel() : request.paymentChannel(),
                    request.priority() == null ? rule.getPriority() : request.priority(),
                    request.active() == null ? rule.isActive() : request.active()
            );
            rules.flush();
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("MERCHANT_RULE_EXISTS", "An identical active merchant rule already exists.");
        }
        audit.record(userId, "MERCHANT_RULE_UPDATED", AuditResult.SUCCESS, metadata,
                "MERCHANT_RULE", rule.getId().toString(), Map.of("matchField", rule.getMatchField().name()));
        return MerchantRuleResponse.from(rule);
    }

    @Transactional
    public void delete(UUID id, RequestMetadata metadata) {
        UUID userId = CurrentUser.requireId();
        MerchantCategoryRule rule = requireOwned(id, userId);
        rule.deactivate();
        audit.record(userId, "MERCHANT_RULE_DEACTIVATED", AuditResult.SUCCESS, metadata,
                "MERCHANT_RULE", rule.getId().toString(), Map.of());
    }

    public MerchantCategoryRule requireOwned(UUID id, UUID userId) {
        return rules.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("MERCHANT_RULE_NOT_FOUND", "Merchant rule was not found."));
    }

    private void validateReferences(UUID userId, UUID categoryId, UUID paymentMethodId) {
        if (categoryId != null && categories.findByIdAndUserId(categoryId, userId).isEmpty()) {
            throw ApiException.notFound("CATEGORY_NOT_FOUND", "Category was not found.");
        }
        if (paymentMethodId != null && paymentMethods.findByIdAndUserId(paymentMethodId, userId).isEmpty()) {
            throw ApiException.notFound("PAYMENT_METHOD_NOT_FOUND", "Payment method was not found.");
        }
    }
}
