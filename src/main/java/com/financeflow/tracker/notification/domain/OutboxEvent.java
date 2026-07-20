package com.financeflow.tracker.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_event")
public class OutboxEvent {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(name = "payload_json", nullable = false, columnDefinition = "text")
    private String payloadJson;

    @Column(name = "idempotency_key", length = 255)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "processing_started_at")
    private Instant processingStartedAt;

    @Column(name = "processing_lease_until")
    private Instant processingLeaseUntil;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected OutboxEvent() {}

    public static OutboxEvent pending(String eventType, String payloadJson) {
        return pending(eventType, payloadJson, null);
    }

    public static OutboxEvent pending(String eventType, String payloadJson, String idempotencyKey) {
        OutboxEvent event = new OutboxEvent();
        event.eventType = eventType;
        event.payloadJson = payloadJson;
        event.idempotencyKey = idempotencyKey;
        event.status = OutboxStatus.PENDING;
        event.nextAttemptAt = Instant.now();
        return event;
    }

    public UUID getId() { return id; }
    public String getEventType() { return eventType; }
    public String getPayloadJson() { return payloadJson; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public OutboxStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
    public Instant getProcessingStartedAt() { return processingStartedAt; }
    public Instant getProcessingLeaseUntil() { return processingLeaseUntil; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getProcessedAt() { return processedAt; }

    public void markProcessing(Instant now, Instant leaseUntil) {
        this.status = OutboxStatus.PROCESSING;
        this.processingStartedAt = now;
        this.processingLeaseUntil = leaseUntil;
    }

    public void markSent() {
        this.status = OutboxStatus.SENT;
        this.processedAt = Instant.now();
        this.lastError = null;
        this.processingLeaseUntil = null;
    }

    public void markRetry(String error, Instant nextAttemptAt) {
        this.attempts++;
        this.lastError = safeError(error);
        this.status = OutboxStatus.PENDING;
        this.nextAttemptAt = nextAttemptAt;
        this.processingLeaseUntil = null;
    }

    public void markFailed(String error) {
        this.attempts++;
        this.status = OutboxStatus.FAILED;
        this.lastError = safeError(error);
        this.processedAt = Instant.now();
        this.processingLeaseUntil = null;
    }

    public void markCancelled() {
        this.status = OutboxStatus.CANCELLED;
        this.processedAt = Instant.now();
        this.processingLeaseUntil = null;
    }

    private String safeError(String error) {
        String value = error == null ? "Unknown outbox failure" : error;
        return value.substring(0, Math.min(value.length(), 1000));
    }
}
