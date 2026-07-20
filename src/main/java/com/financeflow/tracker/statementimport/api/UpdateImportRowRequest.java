package com.financeflow.tracker.statementimport.api;

import com.financeflow.tracker.statementimport.domain.PaymentChannel;
import com.financeflow.tracker.statementimport.domain.TransactionClassification;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record UpdateImportRowRequest(
        Boolean includeInCommit,
        TransactionClassification classification,
        UUID confirmedCategoryId,
        UUID confirmedPaymentMethodId,
        @Size(max = 250) String merchantName,
        PaymentChannel paymentChannel,
        Boolean rememberMerchantRule,
        @NotNull Long version
) {}
