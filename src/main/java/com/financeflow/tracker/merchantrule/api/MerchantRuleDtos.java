package com.financeflow.tracker.merchantrule.api;

import com.financeflow.tracker.merchantrule.domain.MerchantCategoryRule;
import com.financeflow.tracker.merchantrule.domain.MerchantRuleMatchField;
import com.financeflow.tracker.merchantrule.domain.MerchantRuleMatchType;
import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import com.financeflow.tracker.statementimport.domain.TransactionClassification;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class MerchantRuleDtos {
    private MerchantRuleDtos() {}

    public record MerchantRuleRequest(
            @NotBlank @Size(max = 150) String ruleName,
            @NotNull MerchantRuleMatchField matchField,
            @NotNull MerchantRuleMatchType matchType,
            @NotBlank @Size(max = 250) String matchValue,
            @NotNull TransactionClassification classification,
            UUID categoryId,
            UUID paymentMethodId,
            PaymentChannel paymentChannel,
            @Min(0) @Max(10000) int priority,
            Boolean active
    ) {}

    public record MerchantRulePatchRequest(
            @Size(max = 150) String ruleName,
            MerchantRuleMatchField matchField,
            MerchantRuleMatchType matchType,
            @Size(max = 250) String matchValue,
            TransactionClassification classification,
            UUID categoryId,
            UUID paymentMethodId,
            PaymentChannel paymentChannel,
            @Min(0) @Max(10000) Integer priority,
            Boolean active,
            @NotNull Long version
    ) {}

    public record MerchantRuleResponse(
            UUID id,
            String ruleName,
            MerchantRuleMatchField matchField,
            MerchantRuleMatchType matchType,
            String matchValue,
            TransactionClassification classification,
            UUID categoryId,
            UUID paymentMethodId,
            PaymentChannel paymentChannel,
            int priority,
            boolean active,
            int timesUsed,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static MerchantRuleResponse from(MerchantCategoryRule rule) {
            return new MerchantRuleResponse(rule.getId(), rule.getRuleName(), rule.getMatchField(),
                    rule.getMatchType(), rule.getMatchValue(), rule.getClassification(), rule.getCategoryId(),
                    rule.getPaymentMethodId(), rule.getPaymentChannel(), rule.getPriority(), rule.isActive(),
                    rule.getTimesUsed(), rule.getVersion(), rule.getCreatedAt(), rule.getUpdatedAt());
        }
    }
}
