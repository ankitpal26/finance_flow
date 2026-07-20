package com.financeflow.tracker.statementimport.application;

import com.financeflow.tracker.category.domain.ExpenseCategory;
import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import com.financeflow.tracker.statementimport.domain.TransactionClassification;
import com.financeflow.tracker.statementimport.domain.TransactionDirection;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class TransactionClassificationService {
    public ClassificationSuggestion classify(TransactionDirection direction, PaymentChannel channel,
                                             String narration, String merchantName,
                                             List<ExpenseCategory> categories) {
        String text = normalize((merchantName == null ? "" : merchantName) + " " + (narration == null ? "" : narration));
        if (direction == TransactionDirection.CREDIT) {
            if (containsAny(text, "REVERSAL", "REFUND")) return new ClassificationSuggestion(TransactionClassification.REFUND, null, score("0.85"));
            if (text.contains("SALARY")) return new ClassificationSuggestion(TransactionClassification.INCOME, null, score("0.90"));
            return new ClassificationSuggestion(TransactionClassification.INCOME, null, score("0.60"));
        }
        if (containsAny(text, "ATM CASH", "CASH WITHDRAWAL", "CASH WDL") || channel == PaymentChannel.ATM) {
            return new ClassificationSuggestion(TransactionClassification.CASH_WITHDRAWAL, null, score("0.90"));
        }
        if (containsAny(text, "CREDIT CARD PAYMENT", "CARD PAYMENT")) {
            return new ClassificationSuggestion(TransactionClassification.CREDIT_CARD_PAYMENT, null, score("0.90"));
        }
        if (containsAny(text, "MUTUAL FUND", " SIP ", "ZERODHA", "GROWW")) {
            return new ClassificationSuggestion(TransactionClassification.INVESTMENT, null, score("0.88"));
        }
        if (containsAny(text, "LOAN EMI", " EMI ", "LOAN PAYMENT")) {
            return new ClassificationSuggestion(TransactionClassification.LOAN_PAYMENT, null, score("0.86"));
        }
        if (containsAny(text, "SELF TRANSFER", "TRANSFER TO SELF")) {
            return new ClassificationSuggestion(TransactionClassification.TRANSFER, null, score("0.82"));
        }
        if (containsAny(text, "SWIGGY", "ZOMATO", "UBER", "OLA", "NETFLIX", "SPOTIFY")) {
            return new ClassificationSuggestion(TransactionClassification.EXPENSE,
                    suggestCategory(text, categories).orElse(null), score("0.96"));
        }
        if (direction == TransactionDirection.DEBIT) {
            return new ClassificationSuggestion(TransactionClassification.EXPENSE,
                    suggestCategory(text, categories).orElse(null), score("0.65"));
        }
        return new ClassificationSuggestion(TransactionClassification.UNKNOWN, null, score("0.30"));
    }

    private Optional<ExpenseCategory> suggestCategory(String text, List<ExpenseCategory> categories) {
        return categories.stream()
                .filter(ExpenseCategory::isActive)
                .sorted(Comparator.comparingInt(ExpenseCategory::getSortOrder)
                        .thenComparing(ExpenseCategory::getName, String.CASE_INSENSITIVE_ORDER))
                .filter(category -> {
                    String name = normalize(category.getName());
                    return text.contains(name)
                            || (containsAny(text, "SWIGGY", "ZOMATO") && containsAny(name, "FOOD", "LIFESTYLE", "LIFE"))
                            || (containsAny(text, "UBER", "OLA") && containsAny(name, "TRAVEL", "LIFESTYLE", "LIFE"))
                            || (containsAny(text, "NETFLIX", "SPOTIFY") && containsAny(name, "LIFESTYLE", "WANT", "ENJOYMENT"));
                })
                .findFirst()
                .or(() -> categories.stream()
                        .filter(ExpenseCategory::isActive)
                        .sorted(Comparator.comparingInt(ExpenseCategory::getSortOrder)
                                .thenComparing(ExpenseCategory::getName, String.CASE_INSENSITIVE_ORDER))
                        .findFirst());
    }

    private boolean containsAny(String text, String... values) {
        for (String value : values) {
            if (text.contains(value)) return true;
        }
        return false;
    }

    private String normalize(String value) {
        return " " + value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", " ").replaceAll("\\s+", " ") + " ";
    }

    private BigDecimal score(String value) {
        return new BigDecimal(value);
    }

    public record ClassificationSuggestion(
            TransactionClassification classification,
            ExpenseCategory category,
            BigDecimal confidence
    ) {}
}
