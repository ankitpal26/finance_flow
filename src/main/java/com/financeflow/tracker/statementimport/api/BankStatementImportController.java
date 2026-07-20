package com.financeflow.tracker.statementimport.api;

import com.financeflow.tracker.common.web.PageResponse;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.statementimport.application.BankStatementImportService;
import com.financeflow.tracker.statementimport.application.BankStatementInspectionService;
import com.financeflow.tracker.statementimport.application.StatementCommitService;
import com.financeflow.tracker.statementimport.domain.ImportRowStatus;
import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import com.financeflow.tracker.statementimport.domain.TransactionClassification;
import com.financeflow.tracker.statementimport.domain.TransactionDirection;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@Validated
@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/imports")
public class BankStatementImportController {
    private final BankStatementInspectionService inspectionService;
    private final BankStatementImportService importService;
    private final StatementCommitService commitService;

    public BankStatementImportController(BankStatementInspectionService inspectionService,
                                         BankStatementImportService importService,
                                         StatementCommitService commitService) {
        this.inspectionService = inspectionService;
        this.importService = importService;
        this.commitService = commitService;
    }

    @PostMapping(value = "/bank-statements/inspect", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BankStatementInspectionResponse inspect(@RequestPart("file") MultipartFile file,
                                                   HttpServletRequest request) {
        return inspectionService.inspect(file, RequestMetadata.from(request));
    }

    @PostMapping(value = "/bank-statements/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public StatementImportPreviewResponse preview(
            @RequestPart("file") MultipartFile file,
            @Valid @RequestPart("mapping") StatementColumnMappingRequest mapping,
            @RequestParam(required = false) @Size(max = 100) String accountLabel,
            HttpServletRequest request) {
        return importService.preview(file, mapping, accountLabel, RequestMetadata.from(request));
    }

    @GetMapping
    public PageResponse<StatementImportBatchResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        return importService.list(page, size, sortBy, direction);
    }

    @GetMapping("/{importId}")
    public StatementImportBatchResponse get(@PathVariable UUID importId) {
        return importService.get(importId);
    }

    @GetMapping("/{importId}/rows")
    public PageResponse<StatementImportRowResponse> rows(
            @PathVariable UUID importId,
            @RequestParam(required = false) ImportRowStatus reviewStatus,
            @RequestParam(required = false) TransactionClassification classification,
            @RequestParam(required = false) PaymentChannel paymentChannel,
            @RequestParam(required = false) TransactionDirection direction,
            @RequestParam(required = false) Boolean duplicate,
            @RequestParam(required = false) Boolean invalid,
            @RequestParam(required = false) @Size(max = 100) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(defaultValue = "rowNumber") String sort,
            @RequestParam(defaultValue = "asc") String sortDirection) {
        return importService.rows(importId, reviewStatus, classification, paymentChannel, direction,
                duplicate, invalid, query, page, size, sort, sortDirection);
    }

    @PatchMapping("/{importId}/rows/{rowId}")
    public StatementImportRowResponse updateRow(@PathVariable UUID importId, @PathVariable UUID rowId,
                                                @Valid @org.springframework.web.bind.annotation.RequestBody UpdateImportRowRequest request,
                                                HttpServletRequest httpRequest) {
        return importService.updateRow(importId, rowId, request, RequestMetadata.from(httpRequest));
    }

    @PostMapping("/{importId}/bulk-update")
    public StatementImportBatchResponse bulkUpdate(@PathVariable UUID importId,
                                                   @Valid @org.springframework.web.bind.annotation.RequestBody BulkUpdateImportRowsRequest request,
                                                   HttpServletRequest httpRequest) {
        return importService.bulkUpdate(importId, request, RequestMetadata.from(httpRequest));
    }

    @PostMapping("/{importId}/commit")
    public CommitStatementImportResponse commit(@PathVariable UUID importId,
                                                @Valid @org.springframework.web.bind.annotation.RequestBody CommitStatementImportRequest request,
                                                HttpServletRequest httpRequest) {
        return commitService.commit(importId, request, RequestMetadata.from(httpRequest));
    }

    @DeleteMapping("/{importId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable UUID importId, HttpServletRequest httpRequest) {
        importService.cancel(importId, RequestMetadata.from(httpRequest));
    }
}
