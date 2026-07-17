package com.financeflow.tracker.payment.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentMethodRepository extends JpaRepository<PaymentMethod, UUID> {
    List<PaymentMethod> findAllByUserIdOrderBySortOrderAscNameAsc(UUID userId);
    List<PaymentMethod> findAllByUserIdAndActiveTrueOrderBySortOrderAscNameAsc(UUID userId);
    Optional<PaymentMethod> findByIdAndUserId(UUID id, UUID userId);
    boolean existsByUserIdAndNameIgnoreCase(UUID userId, String name);
    long countByUserId(UUID userId);
}
