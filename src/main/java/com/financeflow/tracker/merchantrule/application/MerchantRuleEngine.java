package com.financeflow.tracker.merchantrule.application;

import com.financeflow.tracker.merchantrule.domain.MerchantCategoryRule;
import com.financeflow.tracker.merchantrule.domain.MerchantRuleMatchField;
import com.financeflow.tracker.merchantrule.domain.MerchantRuleMatchType;
import com.financeflow.tracker.merchantrule.infrastructure.MerchantCategoryRuleRepository;
import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class MerchantRuleEngine {
    private final MerchantCategoryRuleRepository rules;

    public MerchantRuleEngine(MerchantCategoryRuleRepository rules) {
        this.rules = rules;
    }

    public List<MerchantCategoryRule> activeRules(UUID userId) {
        return rules.findAllByUserIdAndActiveTrueOrderByPriorityAscCreatedAtAsc(userId);
    }

    public Optional<MerchantCategoryRule> match(List<MerchantCategoryRule> candidates, String merchantName,
                                                String narration, String counterpartyVpa,
                                                String referenceNumber, PaymentChannel channel) {
        return candidates.stream()
                .filter(rule -> rule.matches(merchantName, narration, counterpartyVpa, referenceNumber, channel))
                .min(Comparator
                        .comparingInt(MerchantCategoryRule::getPriority)
                        .thenComparingInt(rule -> matchTypeRank(rule.getMatchType()))
                        .thenComparingInt(rule -> fieldRank(rule.getMatchField()))
                        .thenComparing(MerchantCategoryRule::getCreatedAt));
    }

    private int matchTypeRank(MerchantRuleMatchType type) {
        return switch (type) {
            case EXACT -> 0;
            case STARTS_WITH -> 1;
            case ENDS_WITH -> 2;
            case CONTAINS -> 3;
        };
    }

    private int fieldRank(MerchantRuleMatchField field) {
        return switch (field) {
            case COUNTERPARTY_VPA -> 0;
            case MERCHANT_NAME -> 1;
            case REFERENCE_NUMBER -> 2;
            case PAYMENT_CHANNEL -> 3;
            case NARRATION -> 4;
        };
    }
}
