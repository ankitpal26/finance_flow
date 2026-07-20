package com.financeflow.tracker.notification.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, UUID> {
    Optional<NotificationDelivery> findByIdAndUserId(UUID id, UUID userId);
    Optional<NotificationDelivery> findByIdempotencyKey(String idempotencyKey);
    Optional<NotificationDelivery> findByProviderAndProviderMessageId(String provider, String providerMessageId);
    Page<NotificationDelivery> findAllByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);
    long countByStatus(NotificationDeliveryStatus status);

    @Modifying
    @Query(value = """
            UPDATE notification_delivery
               SET status = 'CANCELLED',
                   cancelled_at = CURRENT_TIMESTAMP(6),
                   provider_status_updated_at = CURRENT_TIMESTAMP(6),
                   updated_at = CURRENT_TIMESTAMP(6)
             WHERE user_id = :userId
               AND channel = 'WHATSAPP'
               AND status IN ('PENDING', 'PROCESSING')
            """, nativeQuery = true)
    int cancelPendingWhatsApp(UUID userId);
}
