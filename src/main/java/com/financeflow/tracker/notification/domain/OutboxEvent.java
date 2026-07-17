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

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected OutboxEvent() {}

    public static OutboxEvent pending(String eventType, String payloadJson) {
        OutboxEvent event = new OutboxEvent();
        event.eventType = eventType;
        event.payloadJson = payloadJson;
        event.status = OutboxStatus.PENDING;
        event.nextAttemptAt = Instant.now();
        return event;
    }

    public UUID getId() { return id; }
    public String getEventType() { return eventType; }
    public String getPayloadJson() { return payloadJson; }
    public OutboxStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getProcessedAt() { return processedAt; }

    public void markProcessing() { this.status = OutboxStatus.PROCESSING; }
    public void markSent() { this.status = OutboxStatus.SENT; this.processedAt = Instant.now(); this.lastError = null; }
    public void markFailed(String error) {
        this.attempts++;
        this.lastError = error == null ? "Unknown mail failure" : error.substring(0, Math.min(error.length(), 1000));
        if (attempts >= 8) {
            this.status = OutboxStatus.FAILED;
        } else {
            this.status = OutboxStatus.PENDING;
            long delayMinutes = Math.min(60, 1L << Math.min(attempts, 6));
            this.nextAttemptAt = Instant.now().plusSeconds(delayMinutes * 60);
        }
    }
}
