package com.financeflow.tracker.statementimport.application;

import com.financeflow.tracker.audit.application.SecurityAuditService;
import com.financeflow.tracker.audit.domain.AuditResult;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.statementimport.api.BankStatementInspectionResponse;
import com.financeflow.tracker.statementimport.parser.HeaderDetectionService;
import com.financeflow.tracker.statementimport.parser.ParsedStatementRow;
import com.financeflow.tracker.statementimport.parser.StatementFileInspector;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class BankStatementInspectionService {
    private static final Pattern BANK_ACCOUNT_NUMBER = Pattern.compile("\\b\\d{10,18}\\b");

    private final StatementFileInspector inspector;
    private final HeaderDetectionService headerDetection;
    private final SecurityAuditService audit;

    public BankStatementInspectionService(StatementFileInspector inspector, HeaderDetectionService headerDetection,
                                          SecurityAuditService audit) {
        this.inspector = inspector;
        this.headerDetection = headerDetection;
        this.audit = audit;
    }

    public BankStatementInspectionResponse inspect(MultipartFile file, RequestMetadata metadata) {
        var uploaded = inspector.inspect(file);
        var detection = headerDetection.detect(uploaded.parsed().headers());
        List<String> warnings = new ArrayList<>();
        warnings.addAll(uploaded.parsed().warnings());
        warnings.addAll(detection.warnings());
        audit.record(CurrentUser.requireId(), "BANK_STATEMENT_INSPECTED", AuditResult.SUCCESS, metadata,
                "STATEMENT_IMPORT", null, Map.of("fileType", uploaded.fileType()));
        return new BankStatementInspectionResponse(
                uploaded.fileName(),
                uploaded.fileType(),
                uploaded.parsed().headers(),
                sampleRows(uploaded.parsed().headers(), uploaded.parsed().rows()),
                detection.mapping(),
                detection.confidence(),
                detection.overallConfidence(),
                warnings
        );
    }

    private List<Map<String, String>> sampleRows(List<String> headers, List<ParsedStatementRow> rows) {
        return rows.stream().limit(10).map(row -> {
            Map<String, String> sample = new LinkedHashMap<>();
            for (String header : headers) {
                sample.put(header, redact(row.value(header)));
            }
            return sample;
        }).toList();
    }

    private String redact(String value) {
        if (value == null) return "";
        return BANK_ACCOUNT_NUMBER.matcher(value).replaceAll(match -> {
            String text = match.group();
            return "****" + text.substring(text.length() - 4);
        });
    }
}
