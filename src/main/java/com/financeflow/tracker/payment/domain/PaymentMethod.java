package com.financeflow.tracker.payment.domain;

import com.financeflow.tracker.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "payment_method")
public class PaymentMethod extends BaseEntity {
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "method_type", nullable = false, length = 32)
    private PaymentMethodType methodType;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active;

    protected PaymentMethod() {}

    public static PaymentMethod create(UUID userId, String name, PaymentMethodType type, int sortOrder) {
        PaymentMethod method = new PaymentMethod();
        method.userId = userId;
        method.name = name.strip();
        method.methodType = type;
        method.sortOrder = sortOrder;
        method.active = true;
        return method;
    }

    public UUID getUserId() { return userId; }
    public String getName() { return name; }
    public PaymentMethodType getMethodType() { return methodType; }
    public int getSortOrder() { return sortOrder; }
    public boolean isActive() { return active; }

    public void update(String name, PaymentMethodType type, int sortOrder, boolean active) {
        this.name = name.strip();
        this.methodType = type;
        this.sortOrder = sortOrder;
        this.active = active;
    }

    public void deactivate() { this.active = false; }
}
