package com.financeflow.tracker.statementimport.parser;

import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.statementimport.api.StatementColumnMappingRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class HeaderDetectionService {
    private static final Map<String, List<String>> ALIASES = Map.ofEntries(
            Map.entry("transactionDateColumn", List.of(
                    "transaction date", "txn date", "date", "posting date")),
            Map.entry("transactionTimestampColumn", List.of(
                    "transaction datetime", "txn datetime", "transaction timestamp", "date time")),
            Map.entry("narrationColumn", List.of(
                    "narration", "description", "remarks", "transaction details", "particulars", "details")),
            Map.entry("referenceNumberColumn", List.of(
                    "reference", "reference no", "ref no", "transaction id", "txn id", "utr", "upi ref no")),
            Map.entry("debitAmountColumn", List.of(
                    "debit", "withdrawal", "withdrawal amount", "debit amount", "dr amount")),
            Map.entry("creditAmountColumn", List.of(
                    "credit", "deposit", "deposit amount", "credit amount", "cr amount")),
            Map.entry("balanceColumn", List.of(
                    "balance", "closing balance", "available balance")),
            Map.entry("directionColumn", List.of(
                    "type", "dr cr", "debit credit", "transaction type")),
            Map.entry("amountColumn", List.of(
                    "amount", "transaction amount", "txn amount")),
            Map.entry("paymentChannelColumn", List.of(
                    "channel", "payment channel", "mode", "transaction mode")),
            Map.entry("merchantNameColumn", List.of(
                    "merchant", "merchant name", "payee", "beneficiary")),
            Map.entry("counterpartyVpaColumn", List.of(
                    "vpa", "upi id", "counterparty vpa"))
    );

    public HeaderDetection detect(List<String> headers) {
        Map<String, List<String>> normalizedToOriginal = new LinkedHashMap<>();
        for (String header : headers) {
            normalizedToOriginal.computeIfAbsent(normalize(header), ignored -> new ArrayList<>()).add(header);
        }

        Map<String, String> detected = new LinkedHashMap<>();
        Map<String, Double> confidence = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : ALIASES.entrySet()) {
            Match match = bestMatch(entry.getValue(), normalizedToOriginal);
            if (match.ambiguous()) {
                warnings.add("Ambiguous mapping for " + entry.getKey() + "; please confirm it manually.");
            }
            if (match.header() != null) {
                detected.put(entry.getKey(), match.header());
                confidence.put(entry.getKey(), match.confidence());
            }
        }

        StatementColumnMappingRequest mapping = new StatementColumnMappingRequest(
                detected.get("transactionDateColumn"),
                null,
                detected.get("transactionTimestampColumn"),
                null,
                detected.get("narrationColumn"),
                detected.get("referenceNumberColumn"),
                detected.get("debitAmountColumn"),
                detected.get("creditAmountColumn"),
                detected.get("amountColumn"),
                detected.get("directionColumn"),
                detected.get("balanceColumn"),
                detected.get("paymentChannelColumn"),
                detected.get("merchantNameColumn"),
                detected.get("counterpartyVpaColumn"),
                null,
                null,
                null,
                ".",
                ",",
                false
        );
        double overall = confidence.values().stream().mapToDouble(Double::doubleValue).average().orElse(0);
        return new HeaderDetection(mapping, confidence, round(overall), warnings);
    }

    public void validate(StatementColumnMappingRequest mapping, List<String> headers) {
        if (mapping == null) {
            throw ApiException.badRequest("STATEMENT_MAPPING_INVALID", "Column mapping is required.");
        }
        if (blank(mapping.transactionDateColumn()) && blank(mapping.transactionTimestampColumn())) {
            throw ApiException.badRequest("STATEMENT_MAPPING_INVALID", "Map a transaction date or timestamp column.");
        }
        if (blank(mapping.narrationColumn()) && blank(mapping.merchantNameColumn())) {
            throw ApiException.badRequest("STATEMENT_MAPPING_INVALID", "Map a narration or merchant column.");
        }
        boolean debitCredit = !blank(mapping.debitAmountColumn()) && !blank(mapping.creditAmountColumn());
        boolean amountDirection = !blank(mapping.amountColumn()) && !blank(mapping.directionColumn());
        if (!debitCredit && !amountDirection) {
            throw ApiException.badRequest("STATEMENT_MAPPING_INVALID",
                    "Map either debit and credit columns, or amount and direction columns.");
        }

        Set<String> available = new LinkedHashSet<>(headers);
        Set<String> mapped = new LinkedHashSet<>();
        for (String column : mappedColumns(mapping)) {
            if (blank(column)) continue;
            if (!available.contains(column)) {
                throw ApiException.badRequest("STATEMENT_MAPPING_INVALID",
                        "Mapped column '" + column + "' was not found in the statement.");
            }
            if (!mapped.add(column)) {
                throw ApiException.badRequest("STATEMENT_MAPPING_INVALID",
                        "Column '" + column + "' is mapped to more than one field.");
            }
        }
    }

    public String normalize(String value) {
        if (value == null) return "";
        return value.replace("\uFEFF", "")
                .strip()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[_:/\\\\#().\\-]+", " ")
                .replaceAll("\\s+", " ")
                .strip();
    }

    private Match bestMatch(List<String> aliases, Map<String, List<String>> normalizedHeaders) {
        List<String> matches = new ArrayList<>();
        double confidence = 0;
        for (String alias : aliases) {
            String normalizedAlias = normalize(alias);
            List<String> exact = normalizedHeaders.get(normalizedAlias);
            if (exact != null) {
                matches.addAll(exact);
                confidence = Math.max(confidence, 0.98);
            }
        }
        if (matches.isEmpty()) {
            for (String alias : aliases) {
                String normalizedAlias = normalize(alias);
                for (Map.Entry<String, List<String>> header : normalizedHeaders.entrySet()) {
                    if (header.getKey().contains(normalizedAlias)) {
                        matches.addAll(header.getValue());
                        confidence = Math.max(confidence, 0.72);
                    }
                }
            }
        }
        if (matches.isEmpty()) return new Match(null, 0, false);
        return new Match(matches.getFirst(), matches.size() == 1 ? confidence : Math.min(confidence, 0.55),
                matches.size() > 1);
    }

    private List<String> mappedColumns(StatementColumnMappingRequest mapping) {
        return List.of(
                value(mapping.transactionDateColumn()),
                value(mapping.transactionTimeColumn()),
                value(mapping.transactionTimestampColumn()),
                value(mapping.valueDateColumn()),
                value(mapping.narrationColumn()),
                value(mapping.referenceNumberColumn()),
                value(mapping.debitAmountColumn()),
                value(mapping.creditAmountColumn()),
                value(mapping.amountColumn()),
                value(mapping.directionColumn()),
                value(mapping.balanceColumn()),
                value(mapping.paymentChannelColumn()),
                value(mapping.merchantNameColumn()),
                value(mapping.counterpartyVpaColumn())
        );
    }

    private String value(String value) {
        return value == null ? "" : value;
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private record Match(String header, double confidence, boolean ambiguous) {}

    public record HeaderDetection(
            StatementColumnMappingRequest mapping,
            Map<String, Double> confidence,
            double overallConfidence,
            List<String> warnings
    ) {}
}
