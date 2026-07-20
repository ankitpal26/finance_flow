package com.financeflow.tracker.statementimport.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.financeflow.tracker.audit.application.SecurityAuditService;
import com.financeflow.tracker.audit.domain.AuditResult;
import com.financeflow.tracker.category.domain.ExpenseCategory;
import com.financeflow.tracker.category.domain.ExpenseCategoryRepository;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.common.web.PageResponse;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.merchantrule.application.MerchantRuleEngine;
import com.financeflow.tracker.merchantrule.domain.MerchantCategoryRule;
import com.financeflow.tracker.notification.application.ImportAlertService;
import com.financeflow.tracker.payment.domain.PaymentMethod;
import com.financeflow.tracker.payment.domain.PaymentMethodRepository;
import com.financeflow.tracker.statementimport.api.BulkUpdateImportRowsRequest;
import com.financeflow.tracker.statementimport.api.ImportSummary;
import com.financeflow.tracker.statementimport.api.StatementColumnMappingRequest;
import com.financeflow.tracker.statementimport.api.StatementImportBatchResponse;
import com.financeflow.tracker.statementimport.api.StatementImportPreviewResponse;
import com.financeflow.tracker.statementimport.api.StatementImportRowResponse;
import com.financeflow.tracker.statementimport.api.UpdateImportRowRequest;
import com.financeflow.tracker.statementimport.domain.ImportRowStatus;
import com.financeflow.tracker.statementimport.domain.ImportedTransaction;
import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import com.financeflow.tracker.statementimport.domain.StatementImportBatch;
import com.financeflow.tracker.statementimport.domain.StatementImportRow;
import com.financeflow.tracker.statementimport.domain.StatementImportStatus;
import com.financeflow.tracker.statementimport.domain.TransactionClassification;
import com.financeflow.tracker.statementimport.domain.TransactionDirection;
import com.financeflow.tracker.statementimport.infrastructure.ImportedTransactionRepository;
import com.financeflow.tracker.statementimport.infrastructure.StatementImportBatchRepository;
import com.financeflow.tracker.statementimport.infrastructure.StatementImportRowRepository;
import com.financeflow.tracker.statementimport.parser.HeaderDetectionService;
import com.financeflow.tracker.statementimport.parser.NormalizedStatementRow;
import com.financeflow.tracker.statementimport.parser.ParsedStatementRow;
import com.financeflow.tracker.statementimport.parser.StatementFileInspector;
import com.financeflow.tracker.statementimport.parser.StatementRowNormalizer;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class BankStatementImportService {
    private static final Set<String> BATCH_SORT_FIELDS = Set.of("createdAt", "updatedAt", "originalFileName", "status");
    private static final Set<String> ROW_SORT_FIELDS = Set.of("rowNumber", "transactionDate", "amount", "createdAt");

    private final StatementFileInspector inspector;
    private final HeaderDetectionService headerDetection;
    private final StatementRowNormalizer normalizer;
    private final PaymentChannelDetectionService channelDetection;
    private final TransactionClassificationService classificationService;
    private final TransactionDeduplicationService deduplication;
    private final MerchantRuleEngine merchantRules;
    private final StatementImportBatchRepository batches;
    private final StatementImportRowRepository rows;
    private final ImportedTransactionRepository importedTransactions;
    private final ExpenseCategoryRepository categories;
    private final PaymentMethodRepository paymentMethods;
    private final ObjectMapper objectMapper;
    private final SecurityAuditService audit;
    private final ImportAlertService importAlerts;

    public BankStatementImportService(StatementFileInspector inspector, HeaderDetectionService headerDetection,
                                      StatementRowNormalizer normalizer,
                                      PaymentChannelDetectionService channelDetection,
                                      TransactionClassificationService classificationService,
                                      TransactionDeduplicationService deduplication,
                                      MerchantRuleEngine merchantRules,
                                      StatementImportBatchRepository batches,
                                      StatementImportRowRepository rows,
                                      ImportedTransactionRepository importedTransactions,
                                      ExpenseCategoryRepository categories,
                                      PaymentMethodRepository paymentMethods,
                                      ObjectMapper objectMapper,
                                      SecurityAuditService audit,
                                      ImportAlertService importAlerts) {
        this.inspector = inspector;
        this.headerDetection = headerDetection;
        this.normalizer = normalizer;
        this.channelDetection = channelDetection;
        this.classificationService = classificationService;
        this.deduplication = deduplication;
        this.merchantRules = merchantRules;
        this.batches = batches;
        this.rows = rows;
        this.importedTransactions = importedTransactions;
        this.categories = categories;
        this.paymentMethods = paymentMethods;
        this.objectMapper = objectMapper;
        this.audit = audit;
        this.importAlerts = importAlerts;
    }

    @Transactional
    public StatementImportPreviewResponse preview(MultipartFile file, StatementColumnMappingRequest mapping,
                                                  String accountLabel, RequestMetadata metadata) {
        UUID userId = CurrentUser.requireId();
        var uploaded = inspector.parseComplete(file);
        headerDetection.validate(mapping, uploaded.parsed().headers());
        String safeAccountLabel = safeAccountLabel(accountLabel == null ? mapping.accountLabel() : accountLabel);
        StatementImportBatch batch = batches.saveAndFlush(StatementImportBatch.preview(
                userId, safeAccountLabel, uploaded.fileName(), uploaded.fileType(), uploaded.sha256(),
                uploaded.parsed().parserName(), json(mapping)));

        List<ExpenseCategory> activeCategories = categories.findAllByUserIdAndActiveTrueOrderBySortOrderAscNameAsc(userId);
        List<PaymentMethod> activeMethods = paymentMethods.findAllByUserIdAndActiveTrueOrderBySortOrderAscNameAsc(userId);
        List<MerchantCategoryRule> activeRules = merchantRules.activeRules(userId);

        List<RowDraft> drafts = new ArrayList<>();
        for (ParsedStatementRow parsedRow : uploaded.parsed().rows()) {
            NormalizedStatementRow normalized = normalizer.normalize(parsedRow, mapping);
            drafts.add(toDraft(userId, batch, parsedRow, normalized, mapping, activeCategories, activeMethods, activeRules));
        }

        Map<String, ImportedTransaction> duplicateMap = importedTransactions
                .findAllByUserIdAndDeduplicationHashIn(userId,
                        drafts.stream().map(RowDraft::deduplicationHash).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(ImportedTransaction::getDeduplicationHash, Function.identity()));

        List<StatementImportRow> staged = new ArrayList<>();
        for (RowDraft draft : drafts) {
            UUID duplicateId = duplicateMap.containsKey(draft.deduplicationHash())
                    ? duplicateMap.get(draft.deduplicationHash()).getId() : null;
            ImportRowStatus status = duplicateId != null ? ImportRowStatus.DUPLICATE : draft.reviewStatus();
            boolean include = duplicateId == null && draft.includeInCommit();
            staged.add(StatementImportRow.create(batch.getId(), userId, draft.rowNumber(), draft.transactionDate(),
                    draft.transactionTimestamp(), draft.valueDate(), draft.direction(), draft.amount(), draft.currencyCode(),
                    draft.paymentChannel(), draft.narration(), draft.referenceNumber(), draft.merchantName(),
                    draft.counterpartyVpa(), draft.balanceAfterTransaction(), draft.classification(), status, include,
                    draft.suggestedCategoryId(), draft.confirmedCategoryId(), draft.suggestedPaymentMethodId(),
                    draft.confirmedPaymentMethodId(), draft.confidenceScore(), draft.deduplicationHash(),
                    draft.deduplicationStrength(), duplicateId, draft.validationError()));
        }
        rows.saveAll(staged);
        recalculateCounters(batch);
        audit.record(userId, "BANK_STATEMENT_PREVIEW_CREATED", AuditResult.SUCCESS, metadata,
                "STATEMENT_IMPORT", batch.getId().toString(), Map.of("fileType", uploaded.fileType(), "rows", staged.size()));
        importAlerts.previewReady(batch);

        return new StatementImportPreviewResponse(batch.getId(), batch.getStatus(), summary(batch),
                rowPage(batch.getId(), userId, null, null, null, null, null, null, null, 0, 50, "rowNumber", "asc"),
                uploaded.parsed().warnings());
    }

    @Transactional(readOnly = true)
    public PageResponse<StatementImportBatchResponse> list(int page, int size, String sortBy, String direction) {
        UUID userId = CurrentUser.requireId();
        int safeSize = Math.min(Math.max(size, 1), 100);
        String safeSort = BATCH_SORT_FIELDS.contains(sortBy) ? sortBy : "createdAt";
        Sort.Direction safeDirection = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        return PageResponse.from(batches.findAllByUserId(userId,
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by(safeDirection, safeSort)))
                .map(this::batchResponse));
    }

    @Transactional(readOnly = true)
    public StatementImportBatchResponse get(UUID importId) {
        return batchResponse(requireBatch(importId, CurrentUser.requireId()));
    }

    @Transactional(readOnly = true)
    public PageResponse<StatementImportRowResponse> rows(UUID importId, ImportRowStatus reviewStatus,
                                                         TransactionClassification classification,
                                                         PaymentChannel paymentChannel,
                                                         TransactionDirection direction,
                                                         Boolean duplicate, Boolean invalid, String query,
                                                         int page, int size, String sortBy, String sortDirection) {
        UUID userId = CurrentUser.requireId();
        requireBatch(importId, userId);
        return rowPage(importId, userId, reviewStatus, classification, paymentChannel, direction,
                duplicate, invalid, query, page, size, sortBy, sortDirection);
    }

    @Transactional
    public StatementImportRowResponse updateRow(UUID importId, UUID rowId, UpdateImportRowRequest request,
                                                RequestMetadata metadata) {
        UUID userId = CurrentUser.requireId();
        StatementImportBatch batch = requireEditableBatch(importId, userId);
        StatementImportRow row = rows.findByIdAndImportBatchIdAndUserId(rowId, importId, userId)
                .orElseThrow(() -> ApiException.notFound("IMPORT_ROW_INVALID", "Import row was not found."));
        if (row.getVersion() != request.version()) {
            throw ApiException.conflict("VERSION_CONFLICT", "The import row has changed. Reload and try again.");
        }
        validateOwnedReferences(userId, request.confirmedCategoryId(), request.confirmedPaymentMethodId());
        row.updateReview(request.includeInCommit(), request.classification(), request.confirmedCategoryId(),
                request.confirmedPaymentMethodId(), request.merchantName(), request.paymentChannel(),
                request.rememberMerchantRule());
        recalculateCounters(batch);
        audit.record(userId, "BANK_STATEMENT_ROW_UPDATED", AuditResult.SUCCESS, metadata,
                "STATEMENT_IMPORT_ROW", row.getId().toString(), Map.of("importId", importId.toString()));
        return rowResponse(row, lookupCategories(List.of(row), userId), lookupPaymentMethods(List.of(row), userId));
    }

    @Transactional
    public StatementImportBatchResponse bulkUpdate(UUID importId, BulkUpdateImportRowsRequest request,
                                                   RequestMetadata metadata) {
        UUID userId = CurrentUser.requireId();
        StatementImportBatch batch = requireEditableBatch(importId, userId);
        validateOwnedReferences(userId, request.categoryId(), request.paymentMethodId());
        List<StatementImportRow> targetRows = rows.findAllByImportBatchIdAndUserIdAndIdInOrderByRowNumberAsc(
                importId, userId, request.rowIds());
        if (targetRows.size() != new LinkedHashSet<>(request.rowIds()).size()) {
            throw ApiException.notFound("IMPORT_ROW_INVALID", "One or more import rows were not found.");
        }
        for (StatementImportRow row : targetRows) {
            switch (request.action()) {
                case INCLUDE -> row.updateReview(true, null, null, null, null, null, null);
                case EXCLUDE -> row.updateReview(false, null, null, null, null, null, null);
                case SET_CATEGORY -> row.updateReview(null, null, request.categoryId(), null, null, null, null);
                case SET_PAYMENT_METHOD -> row.updateReview(null, null, null, request.paymentMethodId(), null, null, null);
                case SET_CLASSIFICATION -> row.updateReview(null, request.classification(), null, null, null, null, null);
                case SET_PAYMENT_CHANNEL -> row.updateReview(null, null, null, null, null, request.paymentChannel(), null);
            }
        }
        recalculateCounters(batch);
        audit.record(userId, "BANK_STATEMENT_ROWS_BULK_UPDATED", AuditResult.SUCCESS, metadata,
                "STATEMENT_IMPORT", importId.toString(), Map.of("rows", targetRows.size(), "action", request.action().name()));
        return batchResponse(batch);
    }

    @Transactional
    public void cancel(UUID importId, RequestMetadata metadata) {
        UUID userId = CurrentUser.requireId();
        StatementImportBatch batch = requireEditableBatch(importId, userId);
        rows.deleteAllByImportBatchId(batch.getId());
        batch.cancel();
        batch.updateCounters(0, 0, 0, 0, 0);
        audit.record(userId, "BANK_STATEMENT_IMPORT_CANCELLED", AuditResult.SUCCESS, metadata,
                "STATEMENT_IMPORT", importId.toString(), Map.of());
    }

    private RowDraft toDraft(UUID userId, StatementImportBatch batch, ParsedStatementRow parsedRow,
                             NormalizedStatementRow normalized, StatementColumnMappingRequest mapping,
                             List<ExpenseCategory> activeCategories, List<PaymentMethod> activeMethods,
                             List<MerchantCategoryRule> activeRules) {
        if (!normalized.valid()) {
            return RowDraft.invalid(parsedRow.rowNumber(), invalidHash(userId, batch.getId(), parsedRow.rowNumber()),
                    normalized.validationError(), normalized.currencyCode());
        }
        PaymentChannel detectedChannel = channelDetection.detect(parsedRow.value(mapping.paymentChannelColumn()), normalized.narration());
        String vpa = normalized.counterpartyVpa() == null
                ? channelDetection.extractVpa(normalized.narration()).orElse(null)
                : normalized.counterpartyVpa();
        String merchant = channelDetection.extractMerchant(normalized.merchantName(), normalized.narration(), detectedChannel);

        TransactionClassificationService.ClassificationSuggestion suggestion =
                classificationService.classify(normalized.direction(), detectedChannel, normalized.narration(), merchant, activeCategories);
        TransactionClassification classification = suggestion.classification();
        PaymentChannel channel = detectedChannel;
        UUID suggestedCategoryId = suggestion.category() == null ? null : suggestion.category().getId();
        UUID suggestedPaymentId = channelDetection.suggestPaymentMethod(channel, activeMethods).map(PaymentMethod::getId).orElse(null);
        BigDecimal confidence = suggestion.confidence();

        var rule = merchantRules.match(activeRules, merchant, normalized.narration(), vpa, normalized.referenceNumber(), channel);
        if (rule.isPresent()) {
            MerchantCategoryRule matched = rule.get();
            classification = matched.getClassification();
            if (matched.getPaymentChannel() != null) channel = matched.getPaymentChannel();
            if (matched.getCategoryId() != null) suggestedCategoryId = matched.getCategoryId();
            if (matched.getPaymentMethodId() != null) suggestedPaymentId = matched.getPaymentMethodId();
            confidence = new BigDecimal("0.9800");
        }

        boolean highConfidenceExpense = normalized.direction() == TransactionDirection.DEBIT
                && classification == TransactionClassification.EXPENSE
                && confidence.compareTo(new BigDecimal("0.75")) >= 0
                && suggestedCategoryId != null
                && suggestedPaymentId != null;
        boolean include = highConfidenceExpense;
        ImportRowStatus status = include ? ImportRowStatus.READY : ImportRowStatus.IGNORED;
        var fingerprint = deduplication.fingerprint(userId, batch.getAccountLabel(), normalized);
        return new RowDraft(parsedRow.rowNumber(), normalized.transactionDate(), normalized.transactionTimestamp(),
                normalized.valueDate(), normalized.direction(), normalized.amount(), normalized.currencyCode(), channel,
                normalized.narration(), normalized.referenceNumber(), merchant, vpa, normalized.balanceAfterTransaction(),
                classification, status, include, suggestedCategoryId, include ? suggestedCategoryId : null,
                suggestedPaymentId, include ? suggestedPaymentId : null, confidence.setScale(4),
                fingerprint.hash(), fingerprint.strength(), null);
    }

    private PageResponse<StatementImportRowResponse> rowPage(UUID importId, UUID userId, ImportRowStatus reviewStatus,
                                                             TransactionClassification classification,
                                                             PaymentChannel paymentChannel,
                                                             TransactionDirection direction,
                                                             Boolean duplicate, Boolean invalid, String query,
                                                             int page, int size, String sortBy, String sortDirection) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        String safeSort = ROW_SORT_FIELDS.contains(sortBy) ? sortBy : "rowNumber";
        Sort.Direction safeDirection = "desc".equalsIgnoreCase(sortDirection) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Page<StatementImportRow> result = rows.findAll(rowSpec(importId, userId, reviewStatus, classification,
                paymentChannel, direction, duplicate, invalid, query),
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by(safeDirection, safeSort)));
        Map<UUID, ExpenseCategory> categoryMap = lookupCategories(result.getContent(), userId);
        Map<UUID, PaymentMethod> paymentMap = lookupPaymentMethods(result.getContent(), userId);
        return new PageResponse<>(result.getContent().stream()
                .map(row -> rowResponse(row, categoryMap, paymentMap)).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages(),
                result.isFirst(), result.isLast());
    }

    private Specification<StatementImportRow> rowSpec(UUID importId, UUID userId, ImportRowStatus reviewStatus,
                                                      TransactionClassification classification,
                                                      PaymentChannel paymentChannel, TransactionDirection direction,
                                                      Boolean duplicate, Boolean invalid, String query) {
        return (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("importBatchId"), importId));
            predicates.add(cb.equal(root.get("userId"), userId));
            if (reviewStatus != null) predicates.add(cb.equal(root.get("reviewStatus"), reviewStatus));
            if (classification != null) predicates.add(cb.equal(root.get("classification"), classification));
            if (paymentChannel != null) predicates.add(cb.equal(root.get("paymentChannel"), paymentChannel));
            if (direction != null) predicates.add(cb.equal(root.get("direction"), direction));
            if (Boolean.TRUE.equals(duplicate)) predicates.add(cb.isNotNull(root.get("duplicateTransactionId")));
            if (Boolean.FALSE.equals(duplicate)) predicates.add(cb.isNull(root.get("duplicateTransactionId")));
            if (Boolean.TRUE.equals(invalid)) predicates.add(cb.equal(root.get("reviewStatus"), ImportRowStatus.INVALID));
            if (Boolean.FALSE.equals(invalid)) predicates.add(cb.notEqual(root.get("reviewStatus"), ImportRowStatus.INVALID));
            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.strip().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("narration")), pattern),
                        cb.like(cb.lower(root.get("merchantName")), pattern),
                        cb.like(cb.lower(root.get("referenceNumber")), pattern),
                        cb.like(cb.lower(root.get("counterpartyVpa")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private StatementImportBatch requireBatch(UUID importId, UUID userId) {
        return batches.findByIdAndUserId(importId, userId)
                .orElseThrow(() -> ApiException.notFound("IMPORT_NOT_FOUND", "Import was not found."));
    }

    private StatementImportBatch requireEditableBatch(UUID importId, UUID userId) {
        StatementImportBatch batch = requireBatch(importId, userId);
        if (batch.getStatus() == StatementImportStatus.COMMITTED
                || batch.getStatus() == StatementImportStatus.PARTIALLY_COMMITTED) {
            throw ApiException.conflict("IMPORT_ALREADY_COMMITTED", "The import has already been committed.");
        }
        if (batch.getStatus() == StatementImportStatus.CANCELLED) {
            throw ApiException.conflict("IMPORT_ALREADY_COMMITTED", "The import has been cancelled.");
        }
        return batch;
    }

    private void validateOwnedReferences(UUID userId, UUID categoryId, UUID paymentMethodId) {
        if (categoryId != null && categories.findByIdAndUserId(categoryId, userId).isEmpty()) {
            throw ApiException.notFound("CATEGORY_NOT_FOUND", "Category was not found.");
        }
        if (paymentMethodId != null && paymentMethods.findByIdAndUserId(paymentMethodId, userId).isEmpty()) {
            throw ApiException.notFound("PAYMENT_METHOD_NOT_FOUND", "Payment method was not found.");
        }
    }

    private void recalculateCounters(StatementImportBatch batch) {
        List<StatementImportRow> currentRows = rows.findAllByImportBatchIdAndUserIdOrderByRowNumberAsc(batch.getId(), batch.getUserId());
        int valid = 0;
        int invalid = 0;
        int duplicates = 0;
        int selected = 0;
        for (StatementImportRow row : currentRows) {
            if (row.getReviewStatus() == ImportRowStatus.INVALID) invalid++; else valid++;
            if (row.getReviewStatus() == ImportRowStatus.DUPLICATE || row.getDuplicateTransactionId() != null) duplicates++;
            if (row.isIncludeInCommit()) selected++;
        }
        batch.updateCounters(currentRows.size(), valid, invalid, duplicates, selected);
    }

    private StatementImportBatchResponse batchResponse(StatementImportBatch batch) {
        return new StatementImportBatchResponse(batch.getId(), batch.getAccountLabel(), batch.getOriginalFileName(),
                batch.getFileType(), batch.getStatus(), summary(batch), batch.getCommittedRows(), batch.getVersion(),
                batch.getCreatedAt(), batch.getUpdatedAt(), batch.getCommittedAt());
    }

    private ImportSummary summary(StatementImportBatch batch) {
        return new ImportSummary(batch.getTotalRows(), batch.getValidRows(), batch.getInvalidRows(),
                batch.getDuplicateRows(), batch.getSelectedRows());
    }

    private StatementImportRowResponse rowResponse(StatementImportRow row, Map<UUID, ExpenseCategory> categoryMap,
                                                   Map<UUID, PaymentMethod> paymentMap) {
        return new StatementImportRowResponse(row.getId(), row.getRowNumber(), row.getTransactionDate(),
                row.getTransactionTimestamp(), row.getDirection(), row.getAmount(), row.getCurrencyCode(),
                row.getPaymentChannel(), row.getNarration(), row.getReferenceNumber(), row.getMerchantName(),
                row.getCounterpartyVpa(), row.getClassification(), row.getReviewStatus(), row.isIncludeInCommit(),
                categoryLookup(row.getSuggestedCategoryId(), categoryMap),
                categoryLookup(row.getConfirmedCategoryId(), categoryMap),
                paymentLookup(row.getSuggestedPaymentMethodId(), paymentMap),
                paymentLookup(row.getConfirmedPaymentMethodId(), paymentMap),
                row.getConfidenceScore(), row.getDeduplicationStrength(), row.getDuplicateTransactionId() != null,
                row.getValidationError(), row.isRememberMerchantRule(), row.getVersion());
    }

    private StatementImportRowResponse.Lookup categoryLookup(UUID id, Map<UUID, ExpenseCategory> categories) {
        ExpenseCategory category = id == null ? null : categories.get(id);
        return category == null ? null : new StatementImportRowResponse.Lookup(category.getId(), category.getName());
    }

    private StatementImportRowResponse.Lookup paymentLookup(UUID id, Map<UUID, PaymentMethod> methods) {
        PaymentMethod method = id == null ? null : methods.get(id);
        return method == null ? null : new StatementImportRowResponse.Lookup(method.getId(), method.getName());
    }

    private Map<UUID, ExpenseCategory> lookupCategories(List<StatementImportRow> sourceRows, UUID userId) {
        Set<UUID> ids = new LinkedHashSet<>();
        sourceRows.forEach(row -> {
            if (row.getSuggestedCategoryId() != null) ids.add(row.getSuggestedCategoryId());
            if (row.getConfirmedCategoryId() != null) ids.add(row.getConfirmedCategoryId());
        });
        Map<UUID, ExpenseCategory> map = new HashMap<>();
        categories.findAllById(ids).stream()
                .filter(category -> category.getUserId().equals(userId))
                .forEach(category -> map.put(category.getId(), category));
        return map;
    }

    private Map<UUID, PaymentMethod> lookupPaymentMethods(List<StatementImportRow> sourceRows, UUID userId) {
        Set<UUID> ids = new LinkedHashSet<>();
        sourceRows.forEach(row -> {
            if (row.getSuggestedPaymentMethodId() != null) ids.add(row.getSuggestedPaymentMethodId());
            if (row.getConfirmedPaymentMethodId() != null) ids.add(row.getConfirmedPaymentMethodId());
        });
        Map<UUID, PaymentMethod> map = new HashMap<>();
        paymentMethods.findAllById(ids).stream()
                .filter(method -> method.getUserId().equals(userId))
                .forEach(method -> map.put(method.getId(), method));
        return map;
    }

    private String safeAccountLabel(String value) {
        if (value == null || value.isBlank()) return null;
        String stripped = value.strip();
        return stripped.length() <= 100 ? stripped : stripped.substring(0, 100);
    }

    private String json(StatementColumnMappingRequest mapping) {
        try {
            return objectMapper.writeValueAsString(mapping);
        } catch (JsonProcessingException exception) {
            throw ApiException.badRequest("STATEMENT_MAPPING_INVALID", "Column mapping could not be serialized.");
        }
    }

    private String invalidHash(UUID userId, UUID batchId, int rowNumber) {
        return sha256("invalid|" + userId + "|" + batchId + "|" + rowNumber);
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private record RowDraft(
            int rowNumber,
            java.time.LocalDate transactionDate,
            java.time.Instant transactionTimestamp,
            java.time.LocalDate valueDate,
            TransactionDirection direction,
            BigDecimal amount,
            String currencyCode,
            PaymentChannel paymentChannel,
            String narration,
            String referenceNumber,
            String merchantName,
            String counterpartyVpa,
            BigDecimal balanceAfterTransaction,
            TransactionClassification classification,
            ImportRowStatus reviewStatus,
            boolean includeInCommit,
            UUID suggestedCategoryId,
            UUID confirmedCategoryId,
            UUID suggestedPaymentMethodId,
            UUID confirmedPaymentMethodId,
            BigDecimal confidenceScore,
            String deduplicationHash,
            com.financeflow.tracker.statementimport.domain.DeduplicationStrength deduplicationStrength,
            String validationError
    ) {
        static RowDraft invalid(int rowNumber, String hash, String error, String currencyCode) {
            return new RowDraft(rowNumber, java.time.LocalDate.of(1970, 1, 1), null, null,
                    TransactionDirection.DEBIT, BigDecimal.ONE, currencyCode, PaymentChannel.UNKNOWN,
                    null, null, null, null, null, TransactionClassification.UNKNOWN, ImportRowStatus.INVALID,
                    false, null, null, null, null, new BigDecimal("0.0000"), hash,
                    com.financeflow.tracker.statementimport.domain.DeduplicationStrength.WEAK, error);
        }
    }
}
