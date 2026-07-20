package com.financeflow.tracker.statementimport.application;

import com.financeflow.tracker.statementimport.domain.DeduplicationStrength;
import com.financeflow.tracker.statementimport.domain.TransactionDirection;
import com.financeflow.tracker.statementimport.parser.NormalizedStatementRow;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
public class TransactionDeduplicationService {
    private static final String VERSION = "bank-statement-v1";

    public Fingerprint fingerprint(UUID userId, String accountLabel, NormalizedStatementRow row) {
        String normalizedReference = normalize(row.referenceNumber());
        DeduplicationStrength strength = normalizedReference == null ? DeduplicationStrength.MEDIUM : DeduplicationStrength.STRONG;
        String source;
        if (normalizedReference != null) {
            source = String.join("|", VERSION, userId.toString(), normalize(accountLabel),
                    row.direction().name(), row.amount().toPlainString(), row.transactionDate().toString(), normalizedReference);
        } else {
            String timestamp = row.transactionTimestamp() == null
                    ? row.transactionDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
                    : row.transactionTimestamp().toString();
            source = String.join("|", VERSION, userId.toString(), normalize(accountLabel), timestamp,
                    row.direction().name(), row.amount().toPlainString(), normalize(row.narration()),
                    row.balanceAfterTransaction() == null ? "" : row.balanceAfterTransaction().toPlainString());
        }
        return new Fingerprint(sha256(source), strength);
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) return "";
        return value.strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    public record Fingerprint(String hash, DeduplicationStrength strength) {}
}
