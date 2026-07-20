package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.notification.configuration.NotificationRetryProperties;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Component
public class NotificationRetryPolicy {
    private final NotificationRetryProperties properties;
    private final SecureRandom random = new SecureRandom();

    public NotificationRetryPolicy(NotificationRetryProperties properties) {
        this.properties = properties;
    }

    public boolean canRetry(int attempts) {
        return attempts < properties.maxAttempts();
    }

    public Instant nextAttemptAt(int attempts, Instant now) {
        long initial = properties.initialDelaySeconds();
        List<Long> delays = List.of(initial, initial * 5, initial * 15, initial * 60, initial * 360);
        int index = Math.max(0, Math.min(attempts, delays.size() - 1));
        long base = delays.get(index);
        long jitter = Math.max(1, Math.round(base * 0.15));
        long delay = base + random.nextLong(jitter + 1);
        return now.plus(Duration.ofSeconds(delay));
    }
}
