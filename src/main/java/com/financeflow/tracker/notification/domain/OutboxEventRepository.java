package com.financeflow.tracker.notification.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {
    List<OutboxEvent> findTop20ByStatusAndNextAttemptAtBeforeOrderByCreatedAtAsc(OutboxStatus status, Instant now);
    Optional<OutboxEvent> findByIdempotencyKey(String idempotencyKey);
    long countByStatus(OutboxStatus status);

    @Query(value = """
            SELECT id
              FROM outbox_event
             WHERE (status = 'PENDING' AND next_attempt_at <= :now)
                OR (status = 'PROCESSING' AND processing_lease_until IS NOT NULL AND processing_lease_until < :now)
             ORDER BY created_at ASC
             LIMIT :limit
            """, nativeQuery = true)
    List<String> findClaimableIds(Instant now, int limit);

    @Modifying
    @Query(value = """
            UPDATE outbox_event
               SET status = 'PROCESSING',
                   processing_started_at = :now,
                   processing_lease_until = :leaseUntil
             WHERE id = :id
               AND (
                    status = 'PENDING'
                    OR (status = 'PROCESSING' AND processing_lease_until IS NOT NULL AND processing_lease_until < :now)
               )
            """, nativeQuery = true)
    int claim(UUID id, Instant now, Instant leaseUntil);

    @Modifying
    @Query(value = """
            UPDATE outbox_event
               SET status = 'CANCELLED',
                   processed_at = CURRENT_TIMESTAMP(6),
                   processing_lease_until = NULL
             WHERE id IN (
                   SELECT outbox_event_id
                     FROM notification_delivery
                    WHERE user_id = :userId
                      AND channel = 'WHATSAPP'
                      AND status IN ('PENDING', 'PROCESSING')
                      AND outbox_event_id IS NOT NULL
             )
               AND status IN ('PENDING', 'PROCESSING')
            """, nativeQuery = true)
    int cancelPendingWhatsApp(UUID userId);
}
