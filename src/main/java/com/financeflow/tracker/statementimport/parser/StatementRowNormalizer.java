package com.financeflow.tracker.statementimport.parser;

import com.financeflow.tracker.statementimport.api.StatementColumnMappingRequest;
import com.financeflow.tracker.statementimport.domain.TransactionDirection;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class StatementRowNormalizer {
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            formatter("dd/MM/uuuu"),
            formatter("dd-MM-uuuu"),
            formatter("dd MMM uuuu"),
            formatter("dd-MMM-uuuu")
    );
    private static final List<DateTimeFormatter> DATE_TIME_FORMATS = List.of(
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd-MM-uuuu HH:mm:ss")
    );

    public NormalizedStatementRow normalize(ParsedStatementRow row, StatementColumnMappingRequest mapping) {
        try {
            rejectFormula(row, mapping.transactionDateColumn(), "transaction date");
            rejectFormula(row, mapping.transactionTimestampColumn(), "transaction timestamp");
            rejectFormula(row, mapping.debitAmountColumn(), "debit amount");
            rejectFormula(row, mapping.creditAmountColumn(), "credit amount");
            rejectFormula(row, mapping.amountColumn(), "amount");
            rejectFormula(row, mapping.directionColumn(), "direction");

            DateParts dateParts = parseDateParts(row, mapping);
            AmountDirection amount = parseAmountAndDirection(row, mapping);
            String narration = normalizeText(firstNonBlank(row.value(mapping.narrationColumn()), row.value(mapping.merchantNameColumn())));
            String merchant = normalizeText(row.value(mapping.merchantNameColumn()));
            String reference = trimToNull(row.value(mapping.referenceNumberColumn()));
            String counterpartyVpa = trimToNull(row.value(mapping.counterpartyVpaColumn()));
            BigDecimal balance = optionalAmount(row.value(mapping.balanceColumn()), mapping);
            String currency = currency(mapping.currencyCode());
            return new NormalizedStatementRow(row.rowNumber(), true, null, dateParts.date(), dateParts.timestamp(),
                    parseOptionalDate(row.value(mapping.valueDateColumn()), mapping), amount.direction(), amount.amount(),
                    currency, truncate(narration, 1000), truncate(reference, 200), truncate(merchant, 250),
                    truncate(counterpartyVpa, 250), balance);
        } catch (IllegalArgumentException exception) {
            return new NormalizedStatementRow(row.rowNumber(), false, exception.getMessage(),
                    LocalDate.of(1970, 1, 1), null, null, TransactionDirection.DEBIT,
                    BigDecimal.ONE, "INR", null, null, null, null, null);
        }
    }

    private DateParts parseDateParts(ParsedStatementRow row, StatementColumnMappingRequest mapping) {
        String timestampValue = row.value(mapping.transactionTimestampColumn());
        if (!blank(timestampValue)) {
            LocalDateTime dateTime = parseDateTime(timestampValue, mapping.dateFormat());
            return new DateParts(dateTime.toLocalDate(), dateTime.toInstant(ZoneOffset.UTC));
        }
        LocalDate date = parseDate(row.value(mapping.transactionDateColumn()), mapping.dateFormat());
        String timeValue = row.value(mapping.transactionTimeColumn());
        if (!blank(timeValue)) {
            LocalDateTime dateTime = LocalDateTime.parse(date + " " + timeValue.strip(),
                    DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm[:ss]"));
            return new DateParts(date, dateTime.toInstant(ZoneOffset.UTC));
        }
        return new DateParts(date, null);
    }

    private AmountDirection parseAmountAndDirection(ParsedStatementRow row, StatementColumnMappingRequest mapping) {
        String debit = row.value(mapping.debitAmountColumn());
        String credit = row.value(mapping.creditAmountColumn());
        if (!blank(debit) || !blank(credit)) {
            BigDecimal debitAmount = optionalAmount(debit, mapping);
            BigDecimal creditAmount = optionalAmount(credit, mapping);
            if (positive(debitAmount) && positive(creditAmount)) {
                throw new IllegalArgumentException("Debit and credit amounts cannot both be present.");
            }
            if (positive(debitAmount)) return new AmountDirection(TransactionDirection.DEBIT, positiveMoney(debitAmount));
            if (positive(creditAmount)) return new AmountDirection(TransactionDirection.CREDIT, positiveMoney(creditAmount));
            throw new IllegalArgumentException("A debit or credit amount is required.");
        }
        BigDecimal amount = parseMoney(row.value(mapping.amountColumn()), mapping);
        TransactionDirection direction = parseDirection(row.value(mapping.directionColumn()));
        if (amount.signum() < 0) {
            if (Boolean.TRUE.equals(mapping.negativeAmountMeansDebit())) {
                direction = TransactionDirection.DEBIT;
            }
            amount = amount.abs();
        }
        return new AmountDirection(direction, positiveMoney(amount));
    }

    private TransactionDirection parseDirection(String value) {
        if (blank(value)) throw new IllegalArgumentException("Direction is required.");
        String normalized = value.strip().toUpperCase(Locale.ROOT).replace(".", "");
        if (normalized.contains("DR") || normalized.contains("DEBIT") || normalized.equals("-")) {
            return TransactionDirection.DEBIT;
        }
        if (normalized.contains("CR") || normalized.contains("CREDIT") || normalized.equals("+")) {
            return TransactionDirection.CREDIT;
        }
        throw new IllegalArgumentException("Direction must identify debit or credit.");
    }

    private LocalDate parseOptionalDate(String value, StatementColumnMappingRequest mapping) {
        return blank(value) ? null : parseDate(value, mapping.dateFormat());
    }

    private LocalDate parseDate(String value, String requestedFormat) {
        if (blank(value)) throw new IllegalArgumentException("Transaction date is required.");
        List<DateTimeFormatter> formatters = new ArrayList<>();
        if (!blank(requestedFormat)) formatters.add(formatter(requestedFormat));
        formatters.addAll(DATE_FORMATS);
        for (DateTimeFormatter formatter : formatters) {
            try {
                return LocalDate.parse(value.strip(), formatter);
            } catch (DateTimeParseException ignored) {
                // Try the next configured format.
            }
        }
        for (DateTimeFormatter formatter : DATE_TIME_FORMATS) {
            try {
                return LocalDateTime.parse(value.strip(), formatter).toLocalDate();
            } catch (DateTimeParseException ignored) {
                // Try the next configured format.
            }
        }
        throw new IllegalArgumentException("Transaction date could not be parsed.");
    }

    private LocalDateTime parseDateTime(String value, String requestedFormat) {
        if (blank(value)) throw new IllegalArgumentException("Transaction timestamp is required.");
        List<DateTimeFormatter> formatters = new ArrayList<>();
        if (!blank(requestedFormat)) formatters.add(formatter(requestedFormat));
        formatters.addAll(DATE_TIME_FORMATS);
        for (DateTimeFormatter formatter : formatters) {
            try {
                return LocalDateTime.parse(value.strip(), formatter);
            } catch (DateTimeParseException ignored) {
                // Try the next configured format.
            }
        }
        return parseDate(value, requestedFormat).atStartOfDay();
    }

    private BigDecimal optionalAmount(String value, StatementColumnMappingRequest mapping) {
        return blank(value) ? null : parseMoney(value, mapping).abs();
    }

    private BigDecimal parseMoney(String value, StatementColumnMappingRequest mapping) {
        if (blank(value)) throw new IllegalArgumentException("Amount is required.");
        String decimal = blank(mapping.decimalSeparator()) ? "." : mapping.decimalSeparator();
        String grouping = blank(mapping.thousandsSeparator()) ? "," : mapping.thousandsSeparator();
        String normalized = value.strip()
                .replace("\u00A0", "")
                .replace("INR", "")
                .replace("Rs.", "")
                .replace("Rs", "")
                .replace("₹", "")
                .replaceAll("(?i)\\b(dr|cr)\\b", "")
                .strip();
        boolean parentheses = normalized.startsWith("(") && normalized.endsWith(")");
        normalized = normalized.replace("(", "").replace(")", "");
        if (!grouping.isEmpty()) normalized = normalized.replace(grouping, "");
        if (!".".equals(decimal)) normalized = normalized.replace(decimal, ".");
        normalized = normalized.replaceAll("[^0-9.\\-]", "");
        if (normalized.isBlank() || "-".equals(normalized)) {
            throw new IllegalArgumentException("Amount could not be parsed.");
        }
        BigDecimal amount = new BigDecimal(normalized);
        if (parentheses) amount = amount.negate();
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal positiveMoney(BigDecimal value) {
        if (value == null || value.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive.");
        }
        return value.abs().setScale(2, RoundingMode.HALF_UP);
    }

    private boolean positive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    private void rejectFormula(ParsedStatementRow row, String column, String fieldName) {
        if (row.formulaIn(column)) {
            throw new IllegalArgumentException("Formula cells are not allowed in the mapped " + fieldName + " column.");
        }
    }

    private String normalizeText(String value) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : WHITESPACE.matcher(trimmed).replaceAll(" ");
    }

    private String firstNonBlank(String first, String second) {
        return blank(first) ? second : first;
    }

    private String trimToNull(String value) {
        return blank(value) ? null : value.strip();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private String currency(String configured) {
        String currency = blank(configured) ? "INR" : configured.strip().toUpperCase(Locale.ROOT);
        if (currency.length() != 3 || !currency.chars().allMatch(Character::isLetter)) {
            throw new IllegalArgumentException("Currency must be a three-letter code.");
        }
        return currency;
    }

    private static DateTimeFormatter formatter(String pattern) {
        return new DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .appendPattern(pattern)
                .toFormatter(Locale.ENGLISH);
    }

    private record DateParts(LocalDate date, Instant timestamp) {}
    private record AmountDirection(TransactionDirection direction, BigDecimal amount) {}
}
