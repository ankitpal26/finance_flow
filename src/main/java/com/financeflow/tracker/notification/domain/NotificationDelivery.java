package com.financeflow.tracker.notification.domain;

import com.financeflow.tracker.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "notification_delivery")
public class NotificationDelivery extends BaseEntity {
    private static final Map<NotificationDeliveryStatus, Integer> RANKS = ranks();

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "outbox_event_id")
    private UUID outboxEventId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 50)
    private NotificationType notificationType;

    @Column(name = "template_key", length = 100)
    private String templateKey;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(name = "provider_message_id", length = 200)
    private String providerMessageId;

    @Column(name = "recipient_last4", length = 4)
    private String recipientLast4;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationDeliveryStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "idempotency_key", nullable = false, length = 255)
    private String idempotencyKey;

    @Column(name = "last_error_code", length = 100)
    private String lastErrorCode;

    @Column(name = "last_error_message", length = 500)
    private String lastErrorMessage;

    @Column(name = "provider_status_updated_at")
    private Instant providerStatusUpdatedAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "failed_at")
    private Instant failedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    protected NotificationDelivery() {}

    public static NotificationDelivery whatsapp(UUID userId, UUID outboxEventId, NotificationType type,
                                                String templateKey, String provider, String recipientLast4,
                                                String idempotencyKey) {
        NotificationDelivery delivery = new NotificationDelivery();
        delivery.userId = userId;
        delivery.outboxEventId = outboxEventId;
        delivery.channel = NotificationChannel.WHATSAPP;
        delivery.notificationType = type;
        delivery.templateKey = templateKey;
        delivery.provider = provider;
        delivery.recipientLast4 = recipientLast4;
        delivery.status = NotificationDeliveryStatus.PENDING;
        delivery.idempotencyKey = idempotencyKey;
        return delivery;
    }

    public void attachOutbox(UUID outboxEventId) {
        this.outboxEventId = outboxEventId;
    }

    public void processing(Instant now) {
        this.status = NotificationDeliveryStatus.PROCESSING;
        this.attempts++;
        this.nextAttemptAt = null;
        this.providerStatusUpdatedAt = now;
    }

    public void accepted(String providerMessageId, String providerStatus, Instant acceptedAt) {
        this.providerMessageId = providerMessageId;
        this.acceptedAt = acceptedAt;
        applyProviderStatus(mapAcceptedStatus(providerStatus), acceptedAt, null, null);
    }

    public void retry(String code, String message, Instant nextAttemptAt) {
        this.status = NotificationDeliveryStatus.PENDING;
        this.nextAttemptAt = nextAttemptAt;
        this.lastErrorCode = safe(code, 100);
        this.lastErrorMessage = safe(message, 500);
    }

    public void fail(String code, String message, Instant now) {
        if (status == NotificationDeliveryStatus.READ || status == NotificationDeliveryStatus.DELIVERED) {
            return;
        }
        this.status = NotificationDeliveryStatus.FAILED;
        this.failedAt = now;
        this.lastErrorCode = safe(code, 100);
        this.lastErrorMessage = safe(message, 500);
        this.providerStatusUpdatedAt = now;
    }

    public void cancel(Instant now) {
        if (status == NotificationDeliveryStatus.SENT
                || status == NotificationDeliveryStatus.DELIVERED
                || status == NotificationDeliveryStatus.READ) {
            return;
        }
        this.status = NotificationDeliveryStatus.CANCELLED;
        this.cancelledAt = now;
        this.providerStatusUpdatedAt = now;
    }

    public void applyProviderStatus(NotificationDeliveryStatus newStatus, Instant now,
                                    String errorCode, String errorMessage) {
        if (!canMoveTo(newStatus)) {
            return;
        }
        this.status = newStatus;
        this.providerStatusUpdatedAt = now;
        switch (newStatus) {
            case ACCEPTED, QUEUED -> {
                if (acceptedAt == null) acceptedAt = now;
            }
            case SENT -> sentAt = now;
            case DELIVERED -> deliveredAt = now;
            case READ -> readAt = now;
            case FAILED -> {
                failedAt = now;
                lastErrorCode = safe(errorCode, 100);
                lastErrorMessage = safe(errorMessage, 500);
            }
            case CANCELLED -> cancelledAt = now;
            case PENDING, PROCESSING -> {
            }
        }
    }

    private boolean canMoveTo(NotificationDeliveryStatus newStatus) {
        if (status == NotificationDeliveryStatus.READ) return false;
        if (status == NotificationDeliveryStatus.DELIVERED
                && (newStatus == NotificationDeliveryStatus.SENT
                || newStatus == NotificationDeliveryStatus.QUEUED
                || newStatus == NotificationDeliveryStatus.ACCEPTED
                || newStatus == NotificationDeliveryStatus.FAILED
                || newStatus == NotificationDeliveryStatus.CANCELLED)) {
            return false;
        }
        if ((status == NotificationDeliveryStatus.FAILED || status == NotificationDeliveryStatus.CANCELLED)
                && newStatus != status) {
            return false;
        }
        return RANKS.getOrDefault(newStatus, 0) >= RANKS.getOrDefault(status, 0);
    }

    private NotificationDeliveryStatus mapAcceptedStatus(String providerStatus) {
        if (providerStatus == null) return NotificationDeliveryStatus.ACCEPTED;
        return switch (providerStatus.toLowerCase()) {
            case "queued", "sending" -> NotificationDeliveryStatus.QUEUED;
            case "sent" -> NotificationDeliveryStatus.SENT;
            case "delivered" -> NotificationDeliveryStatus.DELIVERED;
            case "read" -> NotificationDeliveryStatus.READ;
            case "failed", "undelivered" -> NotificationDeliveryStatus.FAILED;
            case "canceled", "cancelled" -> NotificationDeliveryStatus.CANCELLED;
            default -> NotificationDeliveryStatus.ACCEPTED;
        };
    }

    private static Map<NotificationDeliveryStatus, Integer> ranks() {
        Map<NotificationDeliveryStatus, Integer> ranks = new EnumMap<>(NotificationDeliveryStatus.class);
        ranks.put(NotificationDeliveryStatus.PENDING, 0);
        ranks.put(NotificationDeliveryStatus.PROCESSING, 1);
        ranks.put(NotificationDeliveryStatus.ACCEPTED, 2);
        ranks.put(NotificationDeliveryStatus.QUEUED, 3);
        ranks.put(NotificationDeliveryStatus.SENT, 4);
        ranks.put(NotificationDeliveryStatus.DELIVERED, 5);
        ranks.put(NotificationDeliveryStatus.READ, 6);
        ranks.put(NotificationDeliveryStatus.FAILED, 5);
        ranks.put(NotificationDeliveryStatus.CANCELLED, 5);
        return ranks;
    }

    private String safe(String value, int max) {
        if (value == null) return null;
        String stripped = value.strip();
        return stripped.length() <= max ? stripped : stripped.substring(0, max);
    }

    public UUID getUserId() { return userId; }
    public UUID getOutboxEventId() { return outboxEventId; }
    public NotificationChannel getChannel() { return channel; }
    public NotificationType getNotificationType() { return notificationType; }
    public String getTemplateKey() { return templateKey; }
    public String getProvider() { return provider; }
    public String getProviderMessageId() { return providerMessageId; }
    public String getRecipientLast4() { return recipientLast4; }
    public NotificationDeliveryStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getLastErrorCode() { return lastErrorCode; }
    public String getLastErrorMessage() { return lastErrorMessage; }
    public Instant getProviderStatusUpdatedAt() { return providerStatusUpdatedAt; }
    public Instant getAcceptedAt() { return acceptedAt; }
    public Instant getSentAt() { return sentAt; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public Instant getReadAt() { return readAt; }
    public Instant getFailedAt() { return failedAt; }
    public Instant getCancelledAt() { return cancelledAt; }
}
