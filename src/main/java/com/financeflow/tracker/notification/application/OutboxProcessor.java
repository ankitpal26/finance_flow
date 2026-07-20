package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.notification.domain.OutboxEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
@ConditionalOnProperty(
        prefix = "finance.outbox",
        name = "processing-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class OutboxProcessor {
    private static final Logger log = LoggerFactory.getLogger(OutboxProcessor.class);
    private final OutboxEventClaimService outbox;
    private final NotificationDispatcher dispatcher;

    public OutboxProcessor(OutboxEventClaimService outbox, NotificationDispatcher dispatcher) {
        this.outbox = outbox;
        this.dispatcher = dispatcher;
    }

    @Scheduled(fixedDelayString = "${app.outbox.fixed-delay-ms:10000}")
    public void process() {
        for (String id : outbox.claimableIds(Instant.now(), 20)) {
            outbox.claim(UUID.fromString(id), Instant.now()).ifPresent(this::processClaimed);
        }
    }

    private void processClaimed(OutboxEvent event) {
        try {
            DispatchResult result = dispatcher.dispatch(event);
            if (result.success()) {
                outbox.sent(event.getId());
            } else if (result.retryable()) {
                outbox.retry(event.getId(), result.errorMessage(), result.nextAttemptAt());
            } else {
                outbox.failed(event.getId(), result.errorMessage());
            }
        } catch (Exception exception) {
            log.warn("Outbox event {} failed: {}", event.getId(), exception.getMessage());
            try {
                if (event.getAttempts() + 1 >= 8) {
                    outbox.failed(event.getId(), exception.getMessage());
                } else {
                    long delayMinutes = Math.min(60, 1L << Math.min(event.getAttempts() + 1, 6));
                    outbox.retry(event.getId(), exception.getMessage(), Instant.now().plusSeconds(delayMinutes * 60));
                }
            } catch (Exception updateFailure) {
                log.error("Could not update failed outbox event {}", event.getId(), updateFailure);
            }
        }
    }
}
