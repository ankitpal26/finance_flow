package com.financeflow.tracker.statementimport.api;

import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import com.financeflow.tracker.statementimport.domain.TransactionClassification;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record BulkUpdateImportRowsRequest(
        @NotNull @Size(min = 1, max = 1000) List<UUID> rowIds,
        @NotNull BulkImportRowAction action,
        UUID categoryId,
        UUID paymentMethodId,
        TransactionClassification classification,
        PaymentChannel paymentChannel
) {
    public enum BulkImportRowAction {
        INCLUDE,
        EXCLUDE,
        SET_CATEGORY,
        SET_PAYMENT_METHOD,
        SET_CLASSIFICATION,
        SET_PAYMENT_CHANNEL
    }
}
