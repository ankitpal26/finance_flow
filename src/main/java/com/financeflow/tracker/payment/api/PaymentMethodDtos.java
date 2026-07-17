package com.financeflow.tracker.payment.api;

import com.financeflow.tracker.payment.domain.PaymentMethod;
import com.financeflow.tracker.payment.domain.PaymentMethodType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class PaymentMethodDtos {
    private PaymentMethodDtos() {}

    public record PaymentMethodRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull PaymentMethodType methodType,
            @Min(0) @Max(10000) int sortOrder,
            Boolean active
    ) {}

    public record PaymentMethodResponse(
            UUID id,
            String name,
            PaymentMethodType methodType,
            int sortOrder,
            boolean active,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static PaymentMethodResponse from(PaymentMethod method) {
            return new PaymentMethodResponse(
                    method.getId(), method.getName(), method.getMethodType(), method.getSortOrder(), method.isActive(),
                    method.getVersion(), method.getCreatedAt(), method.getUpdatedAt()
            );
        }
    }
}
