package com.financeflow.tracker.payment.application;

import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.payment.api.PaymentMethodDtos.PaymentMethodRequest;
import com.financeflow.tracker.payment.api.PaymentMethodDtos.PaymentMethodResponse;
import com.financeflow.tracker.payment.domain.PaymentMethod;
import com.financeflow.tracker.payment.domain.PaymentMethodRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class PaymentMethodService {
    private static final int MAX_METHODS = 50;
    private final PaymentMethodRepository methods;

    public PaymentMethodService(PaymentMethodRepository methods) { this.methods = methods; }

    @Transactional(readOnly = true)
    public List<PaymentMethodResponse> list(boolean activeOnly) {
        UUID userId = CurrentUser.requireId();
        List<PaymentMethod> result = activeOnly
                ? methods.findAllByUserIdAndActiveTrueOrderBySortOrderAscNameAsc(userId)
                : methods.findAllByUserIdOrderBySortOrderAscNameAsc(userId);
        return result.stream().map(PaymentMethodResponse::from).toList();
    }

    @Transactional
    public PaymentMethodResponse create(PaymentMethodRequest request) {
        UUID userId = CurrentUser.requireId();
        if (methods.countByUserId(userId) >= MAX_METHODS) {
            throw ApiException.unprocessable("PAYMENT_METHOD_LIMIT_REACHED", "The payment method limit has been reached.");
        }
        if (methods.existsByUserIdAndNameIgnoreCase(userId, request.name().strip())) {
            throw ApiException.conflict("PAYMENT_METHOD_NAME_EXISTS", "A payment method with this name already exists.");
        }
        return PaymentMethodResponse.from(methods.save(PaymentMethod.create(
                userId, request.name(), request.methodType(), request.sortOrder())));
    }

    @Transactional(readOnly = true)
    public PaymentMethodResponse get(UUID id) {
        return PaymentMethodResponse.from(requireOwned(id, CurrentUser.requireId()));
    }

    @Transactional
    public PaymentMethodResponse update(UUID id, PaymentMethodRequest request) {
        UUID userId = CurrentUser.requireId();
        PaymentMethod method = requireOwned(id, userId);
        if (!method.getName().equalsIgnoreCase(request.name().strip())
                && methods.existsByUserIdAndNameIgnoreCase(userId, request.name().strip())) {
            throw ApiException.conflict("PAYMENT_METHOD_NAME_EXISTS", "A payment method with this name already exists.");
        }
        method.update(request.name(), request.methodType(), request.sortOrder(),
                request.active() == null || request.active());
        return PaymentMethodResponse.from(method);
    }

    @Transactional
    public void deactivate(UUID id) { requireOwned(id, CurrentUser.requireId()).deactivate(); }

    public PaymentMethod requireOwned(UUID id, UUID userId) {
        return methods.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("PAYMENT_METHOD_NOT_FOUND", "Payment method was not found."));
    }
}
