package com.financeflow.tracker.statementimport.parser;

import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.statementimport.application.StatementImportProperties;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

@Service
public class StatementFileInspector {
    private final List<StatementFileParser> parsers;
    private final StatementImportProperties properties;

    public StatementFileInspector(List<StatementFileParser> parsers, StatementImportProperties properties) {
        this.parsers = parsers;
        this.properties = properties;
    }

    public UploadedStatement inspect(MultipartFile file) {
        byte[] content = validateAndRead(file);
        String fileName = sanitizeFileName(file.getOriginalFilename());
        String fileType = fileType(fileName);
        validateSignature(fileType, content);
        ParsedStatementFile parsed = parser(fileType).parse(
                fileType, content, properties.getPreviewSampleRows(),
                properties.getMaxColumns(), properties.getPreviewSampleRows());
        return new UploadedStatement(fileName, fileType, sha256(content), parsed);
    }

    public UploadedStatement parseComplete(MultipartFile file) {
        byte[] content = validateAndRead(file);
        String fileName = sanitizeFileName(file.getOriginalFilename());
        String fileType = fileType(fileName);
        validateSignature(fileType, content);
        ParsedStatementFile parsed = parser(fileType).parse(
                fileType, content, properties.getMaxRows(), properties.getMaxColumns(), 0);
        return new UploadedStatement(fileName, fileType, sha256(content), parsed);
    }

    public String sanitizeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) return "statement";
        String cleaned = fileName.replace('\\', '/');
        cleaned = Paths.get(cleaned).getFileName().toString().strip();
        cleaned = cleaned.replaceAll("[\\r\\n\\t]", "_");
        if (cleaned.length() > 255) {
            cleaned = cleaned.substring(cleaned.length() - 255);
        }
        return cleaned.isBlank() ? "statement" : cleaned;
    }

    private byte[] validateAndRead(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("STATEMENT_FILE_EMPTY", "Upload a non-empty statement file.");
        }
        if (file.getSize() > properties.getMaxFileSizeBytes()) {
            throw ApiException.badRequest("STATEMENT_FILE_TOO_LARGE", "The statement file exceeds the size limit.");
        }
        try {
            byte[] content = file.getBytes();
            if (content.length == 0) {
                throw ApiException.badRequest("STATEMENT_FILE_EMPTY", "Upload a non-empty statement file.");
            }
            return content;
        } catch (IOException exception) {
            throw ApiException.badRequest("STATEMENT_PARSE_FAILED", "The statement file could not be read.");
        }
    }

    private String fileType(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".csv")) return "CSV";
        if (lower.endsWith(".xls")) return "XLS";
        if (lower.endsWith(".xlsx")) return "XLSX";
        throw ApiException.badRequest("UNSUPPORTED_STATEMENT_FILE", "Only CSV, XLS, and XLSX statements are supported.");
    }

    private StatementFileParser parser(String fileType) {
        return parsers.stream()
                .filter(candidate -> candidate.supports(fileType))
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("UNSUPPORTED_STATEMENT_FILE",
                        "Only CSV, XLS, and XLSX statements are supported."));
    }

    private void validateSignature(String fileType, byte[] content) {
        if ("XLSX".equals(fileType) && !startsWith(content, new byte[]{0x50, 0x4B})) {
            throw ApiException.badRequest("UNSUPPORTED_STATEMENT_FILE", "The XLSX file signature is invalid.");
        }
        if ("XLS".equals(fileType) && !startsWith(content, new byte[]{
                (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0})) {
            throw ApiException.badRequest("UNSUPPORTED_STATEMENT_FILE", "The XLS file signature is invalid.");
        }
    }

    private boolean startsWith(byte[] content, byte[] signature) {
        if (content.length < signature.length) return false;
        for (int i = 0; i < signature.length; i++) {
            if (content[i] != signature[i]) return false;
        }
        return true;
    }

    private String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    public record UploadedStatement(
            String fileName,
            String fileType,
            String sha256,
            ParsedStatementFile parsed
    ) {}
}
