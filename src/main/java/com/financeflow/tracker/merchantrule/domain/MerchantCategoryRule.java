package com.financeflow.tracker.merchantrule.domain;

import com.financeflow.tracker.common.domain.BaseEntity;
import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import com.financeflow.tracker.statementimport.domain.TransactionClassification;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "merchant_category_rule")
public class MerchantCategoryRule extends BaseEntity {
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "rule_name", nullable = false, length = 150)
    private String ruleName;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_field", nullable = false, length = 30)
    private MerchantRuleMatchField matchField;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_type", nullable = false, length = 30)
    private MerchantRuleMatchType matchType;

    @Column(name = "match_value", nullable = false, length = 250)
    private String matchValue;

    @Column(name = "normalized_match_value", nullable = false, length = 250)
    private String normalizedMatchValue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TransactionClassification classification;

    @Column(name = "category_id")
    private UUID categoryId;

    @Column(name = "payment_method_id")
    private UUID paymentMethodId;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_channel", length = 30)
    private PaymentChannel paymentChannel;

    @Column(nullable = false)
    private int priority;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "times_used", nullable = false)
    private int timesUsed;

    protected MerchantCategoryRule() {}

    public static MerchantCategoryRule create(UUID userId, String ruleName, MerchantRuleMatchField matchField,
                                              MerchantRuleMatchType matchType, String matchValue,
                                              TransactionClassification classification, UUID categoryId,
                                              UUID paymentMethodId, PaymentChannel paymentChannel,
                                              int priority) {
        MerchantCategoryRule rule = new MerchantCategoryRule();
        rule.userId = userId;
        rule.update(ruleName, matchField, matchType, matchValue, classification, categoryId,
                paymentMethodId, paymentChannel, priority, true);
        rule.timesUsed = 0;
        return rule;
    }

    public void update(String ruleName, MerchantRuleMatchField matchField, MerchantRuleMatchType matchType,
                       String matchValue, TransactionClassification classification, UUID categoryId,
                       UUID paymentMethodId, PaymentChannel paymentChannel, int priority, boolean active) {
        this.ruleName = ruleName.strip();
        this.matchField = matchField;
        this.matchType = matchType;
        this.matchValue = matchValue.strip();
        this.normalizedMatchValue = normalize(matchValue);
        this.classification = classification;
        this.categoryId = categoryId;
        this.paymentMethodId = paymentMethodId;
        this.paymentChannel = paymentChannel;
        this.priority = priority;
        this.active = active;
    }

    public boolean matches(String merchantName, String narration, String counterpartyVpa,
                           String referenceNumber, PaymentChannel channel) {
        String candidate = switch (matchField) {
            case MERCHANT_NAME -> merchantName;
            case NARRATION -> narration;
            case COUNTERPARTY_VPA -> counterpartyVpa;
            case REFERENCE_NUMBER -> referenceNumber;
            case PAYMENT_CHANNEL -> channel == null ? null : channel.name();
        };
        String normalized = normalize(candidate);
        if (normalized == null) return false;
        return switch (matchType) {
            case EXACT -> normalized.equals(normalizedMatchValue);
            case CONTAINS -> normalized.contains(normalizedMatchValue);
            case STARTS_WITH -> normalized.startsWith(normalizedMatchValue);
            case ENDS_WITH -> normalized.endsWith(normalizedMatchValue);
        };
    }

    public void incrementTimesUsed() {
        this.timesUsed++;
    }

    public void deactivate() {
        this.active = false;
    }

    public UUID getUserId() { return userId; }
    public String getRuleName() { return ruleName; }
    public MerchantRuleMatchField getMatchField() { return matchField; }
    public MerchantRuleMatchType getMatchType() { return matchType; }
    public String getMatchValue() { return matchValue; }
    public String getNormalizedMatchValue() { return normalizedMatchValue; }
    public TransactionClassification getClassification() { return classification; }
    public UUID getCategoryId() { return categoryId; }
    public UUID getPaymentMethodId() { return paymentMethodId; }
    public PaymentChannel getPaymentChannel() { return paymentChannel; }
    public int getPriority() { return priority; }
    public boolean isActive() { return active; }
    public int getTimesUsed() { return timesUsed; }

    public static String normalize(String value) {
        if (value == null || value.isBlank()) return null;
        return value.strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }
}
