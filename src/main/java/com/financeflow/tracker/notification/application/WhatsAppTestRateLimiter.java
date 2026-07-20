package com.financeflow.tracker.notification.application;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class WhatsAppTestRateLimiter {
    private static final Duration WINDOW = Duration.ofHours(1);
    private static final int LIMIT = 3;
    private final Map<UUID, Deque<Instant>> attempts = new ConcurrentHashMap<>();

    public boolean tryAcquire(UUID userId, Instant now) {
        Deque<Instant> userAttempts = attempts.computeIfAbsent(userId, ignored -> new ArrayDeque<>());
        synchronized (userAttempts) {
            while (!userAttempts.isEmpty() && userAttempts.peekFirst().plus(WINDOW).isBefore(now)) {
                userAttempts.removeFirst();
            }
            if (userAttempts.size() >= LIMIT) {
                return false;
            }
            userAttempts.addLast(now);
            return true;
        }
    }
}
