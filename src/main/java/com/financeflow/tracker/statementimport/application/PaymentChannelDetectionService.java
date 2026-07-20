package com.financeflow.tracker.statementimport.application;

import com.financeflow.tracker.payment.domain.PaymentMethod;
import com.financeflow.tracker.payment.domain.PaymentMethodType;
import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PaymentChannelDetectionService {
    private static final Pattern VPA = Pattern.compile("(?i)(?<![a-z0-9._-])([a-z0-9][a-z0-9._-]{1,63}@[a-z][a-z0-9.-]{1,63})(?![a-z0-9._-])");

    public PaymentChannel detect(String explicitChannel, String narration) {
        String text = normalize((explicitChannel == null || explicitChannel.isBlank()) ? narration : explicitChannel + " " + narration);
        if (text.contains("UPI") || text.contains(" UTR ") || text.contains("@UPI")) return PaymentChannel.UPI;
        if (text.contains("POS") || text.contains("ECOM") || text.contains("VISA")
                || text.contains("MASTERCARD") || text.contains("CARD")) return PaymentChannel.CARD;
        if (text.contains("ATM") || text.contains("CASH WDL") || text.contains("CASH WITHDRAWAL")) return PaymentChannel.ATM;
        if (text.contains("IMPS")) return PaymentChannel.IMPS;
        if (text.contains("NEFT")) return PaymentChannel.NEFT;
        if (text.contains("RTGS")) return PaymentChannel.RTGS;
        if (text.contains("ACH") || text.contains("NACH") || text.contains("ECS") || text.contains("AUTO DEBIT")) {
            return PaymentChannel.AUTO_DEBIT;
        }
        if (text.contains("CHEQUE") || text.contains(" CHQ ")) return PaymentChannel.CHEQUE;
        if (text.contains("TRANSFER")) return PaymentChannel.BANK_TRANSFER;
        return PaymentChannel.UNKNOWN;
    }

    public Optional<String> extractVpa(String text) {
        if (text == null) return Optional.empty();
        Matcher matcher = VPA.matcher(text);
        if (!matcher.find()) return Optional.empty();
        String candidate = matcher.group(1).toLowerCase(Locale.ROOT);
        int delimiter = Math.max(candidate.lastIndexOf('-'), candidate.lastIndexOf('/'));
        if (delimiter >= 0 && delimiter + 1 < candidate.length()) {
            candidate = candidate.substring(delimiter + 1);
        }
        return candidate.contains("@") ? Optional.of(candidate) : Optional.empty();
    }

    public String extractMerchant(String mappedMerchant, String narration, PaymentChannel channel) {
        if (mappedMerchant != null && !mappedMerchant.isBlank()) return cleanMerchant(mappedMerchant);
        if (narration == null || narration.isBlank()) return null;
        String value = narration.strip();
        if (channel == PaymentChannel.UPI && value.toUpperCase(Locale.ROOT).startsWith("UPI")) {
            String[] parts = value.split("[-/]");
            for (String part : parts) {
                String cleaned = cleanMerchant(part);
                if (cleaned != null && !List.of("UPI", "DR", "CR", "REF", "PAY").contains(cleaned)) {
                    return cleaned;
                }
            }
        }
        for (String token : value.split("[-/]")) {
            String cleaned = cleanMerchant(token);
            if (cleaned != null && cleaned.length() >= 3 && !cleaned.matches("\\d+")) return cleaned;
        }
        return cleanMerchant(value);
    }

    public Optional<PaymentMethod> suggestPaymentMethod(PaymentChannel channel, List<PaymentMethod> candidates) {
        List<PaymentMethodType> preferredTypes = switch (channel == null ? PaymentChannel.UNKNOWN : channel) {
            case UPI -> List.of(PaymentMethodType.UPI);
            case CARD -> List.of(PaymentMethodType.CREDIT_CARD, PaymentMethodType.DEBIT_CARD);
            case ATM, CASH -> List.of(PaymentMethodType.CASH);
            case IMPS, NEFT, RTGS, BANK_TRANSFER, AUTO_DEBIT, CHEQUE -> List.of(PaymentMethodType.BANK_TRANSFER);
            case OTHER, UNKNOWN -> List.of(PaymentMethodType.OTHER);
        };
        return candidates.stream()
                .filter(PaymentMethod::isActive)
                .sorted(Comparator
                        .comparingInt((PaymentMethod method) -> preferredTypes.indexOf(method.getMethodType()) < 0
                                ? 100 : preferredTypes.indexOf(method.getMethodType()))
                        .thenComparingInt(PaymentMethod::getSortOrder)
                        .thenComparing(PaymentMethod::getName, String.CASE_INSENSITIVE_ORDER))
                .filter(method -> preferredTypes.contains(method.getMethodType())
                        || method.getName().equalsIgnoreCase(channel == null ? "" : channel.name()))
                .findFirst();
    }

    private String normalize(String value) {
        if (value == null) return "";
        return " " + value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9@]+", " ").replaceAll("\\s+", " ") + " ";
    }

    private String cleanMerchant(String value) {
        if (value == null || value.isBlank()) return null;
        String cleaned = value.replaceAll("(?i)\\b(upi|dr|cr|ref|utr|pos|ecom|ach|nach|ecs)\\b", " ")
                .replaceAll("[^A-Za-z0-9 &._-]", " ")
                .replaceAll("\\s+", " ")
                .strip()
                .toUpperCase(Locale.ROOT);
        return cleaned.isBlank() ? null : cleaned;
    }
}
