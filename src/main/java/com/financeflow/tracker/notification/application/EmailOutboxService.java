package com.financeflow.tracker.notification.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.financeflow.tracker.notification.domain.OutboxEvent;
import com.financeflow.tracker.notification.domain.OutboxEventRepository;
import org.springframework.stereotype.Service;

@Service
public class EmailOutboxService {
    public static final String VERIFICATION = "EMAIL_VERIFICATION";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";

    private final OutboxEventRepository events;
    private final ObjectMapper objectMapper;

    public EmailOutboxService(OutboxEventRepository events, ObjectMapper objectMapper) {
        this.events = events;
        this.objectMapper = objectMapper;
    }

    public void enqueueVerification(String email, String displayName, String link) {
        enqueue(VERIFICATION, new EmailPayload(email, displayName, link));
    }

    public void enqueuePasswordReset(String email, String displayName, String link) {
        enqueue(PASSWORD_RESET, new EmailPayload(email, displayName, link));
    }

    private void enqueue(String type, EmailPayload payload) {
        try {
            events.save(OutboxEvent.pending(type, objectMapper.writeValueAsString(payload)));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize email event", exception);
        }
    }

    public record EmailPayload(String email, String displayName, String link) {}
}
