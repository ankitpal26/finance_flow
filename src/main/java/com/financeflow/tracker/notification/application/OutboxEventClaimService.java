package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.notification.domain.OutboxEvent;
import com.financeflow.tracker.notification.domain.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class OutboxEventClaimService {
    private static final Duration LEASE = Duration.ofMinutes(5);
    private final OutboxEventRepository events;

    public OutboxEventClaimService(OutboxEventRepository events) {
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<String> claimableIds(Instant now, int limit) {
        return events.findClaimableIds(now, limit);
    }

    @Transactional
    public Optional<OutboxEvent> claim(UUID id, Instant now) {
        int updated = events.claim(id, now, now.plus(LEASE));
        return updated == 1 ? events.findById(id) : Optional.empty();
    }

    @Transactional
    public void sent(UUID id) {
        events.findById(id).ifPresent(OutboxEvent::markSent);
    }

    @Transactional
    public void retry(UUID id, String message, Instant nextAttemptAt) {
        events.findById(id).ifPresent(event -> event.markRetry(message, nextAttemptAt));
    }

    @Transactional
    public void failed(UUID id, String message) {
        events.findById(id).ifPresent(event -> event.markFailed(message));
    }
}
