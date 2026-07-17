package com.financeflow.tracker.notification.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.financeflow.tracker.notification.application.EmailOutboxService.EmailPayload;
import com.financeflow.tracker.notification.domain.OutboxEvent;
import com.financeflow.tracker.notification.domain.OutboxEventRepository;
import com.financeflow.tracker.notification.domain.OutboxStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class OutboxProcessor {
    private static final Logger log = LoggerFactory.getLogger(OutboxProcessor.class);
    private final OutboxEventRepository events;
    private final ObjectMapper objectMapper;
    private final JavaMailSender mailSender;
    private final String from;

    public OutboxProcessor(OutboxEventRepository events, ObjectMapper objectMapper,
                           JavaMailSender mailSender,
                           @Value("${app.mail-from:noreply@financeflow.local}") String from) {
        this.events = events;
        this.objectMapper = objectMapper;
        this.mailSender = mailSender;
        this.from = from;
    }

    @Scheduled(fixedDelayString = "${app.outbox.fixed-delay-ms:10000}")
    @Transactional
    public void process() {
        for (OutboxEvent event : events.findTop20ByStatusAndNextAttemptAtBeforeOrderByCreatedAtAsc(
                OutboxStatus.PENDING, Instant.now())) {
            try {
                event.markProcessing();
                EmailPayload payload = objectMapper.readValue(event.getPayloadJson(), EmailPayload.class);
                send(event.getEventType(), payload);
                event.markSent();
            } catch (Exception exception) {
                log.warn("Outbox event {} failed: {}", event.getId(), exception.getMessage());
                event.markFailed(exception.getMessage());
            }
        }
    }

    private void send(String type, EmailPayload payload) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(payload.email());
        if (EmailOutboxService.VERIFICATION.equals(type)) {
            message.setSubject("Verify your Finance Flow account");
            message.setText("Hello " + payload.displayName() + ",\n\nVerify your email:\n" + payload.link()
                    + "\n\nThis link expires automatically.");
        } else if (EmailOutboxService.PASSWORD_RESET.equals(type)) {
            message.setSubject("Reset your Finance Flow password");
            message.setText("Hello " + payload.displayName() + ",\n\nReset your password:\n" + payload.link()
                    + "\n\nIf you did not request this, ignore the email.");
        } else {
            throw new IllegalArgumentException("Unsupported outbox event type: " + type);
        }
        mailSender.send(message);
    }
}
