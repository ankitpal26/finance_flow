package com.financeflow.tracker.payment.api;

import org.springframework.security.access.prepost.PreAuthorize;
import com.financeflow.tracker.payment.api.PaymentMethodDtos.PaymentMethodRequest;
import com.financeflow.tracker.payment.api.PaymentMethodDtos.PaymentMethodResponse;
import com.financeflow.tracker.payment.application.PaymentMethodService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/payment-methods")
public class PaymentMethodController {
    private final PaymentMethodService service;

    public PaymentMethodController(PaymentMethodService service) { this.service = service; }

    @GetMapping
    public List<PaymentMethodResponse> list(@RequestParam(defaultValue = "true") boolean active) {
        return service.list(active);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentMethodResponse create(@Valid @RequestBody PaymentMethodRequest request) {
        return service.create(request);
    }

    @GetMapping("/{id}")
    public PaymentMethodResponse get(@PathVariable UUID id) { return service.get(id); }

    @PutMapping("/{id}")
    public PaymentMethodResponse update(@PathVariable UUID id, @Valid @RequestBody PaymentMethodRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) { service.deactivate(id); }
}
