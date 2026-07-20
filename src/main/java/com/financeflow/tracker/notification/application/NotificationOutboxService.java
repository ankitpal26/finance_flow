package com.financeflow.tracker.notification.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.notification.domain.NotificationDelivery;
import com.financeflow.tracker.notification.domain.NotificationType;
import com.financeflow.tracker.notification.domain.OutboxEvent;
import com.financeflow.tracker.notification.domain.OutboxEventRepository;
import com.financeflow.tracker.notification.domain.UserNotificationPreference;
import com.financeflow.tracker.notification.domain.UserNotificationPreferenceRepository;
import com.financeflow.tracker.notification.whatsapp.WhatsAppTemplateResolver;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;

@Service
public class NotificationOutboxService {
    public static final String NOTIFICATION_EVENT = "NOTIFICATION";

    private final OutboxEventRepository outboxEvents;
    private final NotificationDeliveryService deliveries;
    private final UserNotificationPreferenceRepository preferences;
    private final WhatsAppTemplateResolver templateResolver;
    private final ObjectMapper objectMapper;

    public NotificationOutboxService(OutboxEventRepository outboxEvents,
                                     NotificationDeliveryService deliveries,
                                     UserNotificationPreferenceRepository preferences,
                                     WhatsAppTemplateResolver templateResolver,
                                     ObjectMapper objectMapper) {
        this.outboxEvents = outboxEvents;
        this.deliveries = deliveries;
        this.preferences = preferences;
        this.templateResolver = templateResolver;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public NotificationDelivery enqueueTest(UserNotificationPreference preference, String clientRequestId) {
        String key = "TEST_WHATSAPP:" + preference.getUserId() + ":" + clientRequestId;
        WhatsAppOutboxPayload payload = WhatsAppOutboxPayload.whatsapp(
                NotificationType.TEST_WHATSAPP, preference.getUserId(), key);
        return enqueue(preference, payload).orElseThrow();
    }

    @Transactional
    public Optional<NotificationDelivery> enqueueDaily(UserNotificationPreference preference, LocalDate localDate) {
        String key = "DAILY_EXPENSE_SUMMARY:" + preference.getUserId() + ":" + localDate;
        return enqueue(preference, new WhatsAppOutboxPayload(
                com.financeflow.tracker.notification.domain.NotificationChannel.WHATSAPP,
                NotificationType.DAILY_EXPENSE_SUMMARY, preference.getUserId(),
                localDate, null, null, null, null, null, null, key));
    }

    @Transactional
    public Optional<NotificationDelivery> enqueueWeekly(UserNotificationPreference preference, LocalDate weekStart) {
        String key = "WEEKLY_EXPENSE_SUMMARY:" + preference.getUserId() + ":" + weekStart;
        return enqueue(preference, new WhatsAppOutboxPayload(
                com.financeflow.tracker.notification.domain.NotificationChannel.WHATSAPP,
                NotificationType.WEEKLY_EXPENSE_SUMMARY, preference.getUserId(),
                null, weekStart, null, null, null, null, null, key));
    }

    @Transactional
    public Optional<NotificationDelivery> enqueueBudgetAlert(UUID userId, YearMonth month,
                                                             BudgetBucket bucket, int threshold) {
        return preferenceIfEnabled(userId, NotificationType.BUDGET_THRESHOLD_ALERT)
                .flatMap(preference -> {
                    String key = "BUDGET_THRESHOLD_ALERT:" + userId + ":" + month + ":" + bucket + ":" + threshold;
                    return enqueue(preference, new WhatsAppOutboxPayload(
                            com.financeflow.tracker.notification.domain.NotificationChannel.WHATSAPP,
                            NotificationType.BUDGET_THRESHOLD_ALERT, userId,
                            null, null, month, bucket, threshold, null, null, key));
                });
    }

    @Transactional
    public Optional<NotificationDelivery> enqueueImportReview(UUID userId, UUID importId) {
        return preferenceIfEnabled(userId, NotificationType.IMPORT_REVIEW_READY)
                .flatMap(preference -> {
                    String key = "IMPORT_REVIEW_READY:" + userId + ":" + importId;
                    return enqueue(preference, new WhatsAppOutboxPayload(
                            com.financeflow.tracker.notification.domain.NotificationChannel.WHATSAPP,
                            NotificationType.IMPORT_REVIEW_READY, userId,
                            null, null, null, null, null, importId, null, key));
                });
    }

    @Transactional
    public Optional<NotificationDelivery> enqueueSecurity(UUID userId, NotificationType type, UUID auditEventId) {
        if (type != NotificationType.SECURITY_LOGIN_ALERT && type != NotificationType.PASSWORD_CHANGED_ALERT) {
            throw new IllegalArgumentException("Unsupported security notification type: " + type);
        }
        return preferenceIfEnabled(userId, type)
                .flatMap(preference -> {
                    String key = type.name() + ":" + userId + ":" + auditEventId;
                    return enqueue(preference, new WhatsAppOutboxPayload(
                            com.financeflow.tracker.notification.domain.NotificationChannel.WHATSAPP,
                            type, userId, null, null, null, null, null, null, auditEventId, key));
                });
    }

    @Transactional(readOnly = true)
    public boolean exists(String idempotencyKey) {
        return deliveries.findByIdempotencyKey(idempotencyKey).isPresent()
                || outboxEvents.findByIdempotencyKey(idempotencyKey).isPresent();
    }

    private Optional<UserNotificationPreference> preferenceIfEnabled(UUID userId, NotificationType type) {
        return preferences.findByUserId(userId)
                .filter(preference -> preference.canSendWhatsApp() && preference.isEnabledFor(type));
    }

    private Optional<NotificationDelivery> enqueue(UserNotificationPreference preference, WhatsAppOutboxPayload payload) {
        Optional<NotificationDelivery> existing = deliveries.findByIdempotencyKey(payload.idempotencyKey());
        if (existing.isPresent()) {
            return existing;
        }
        if (!preference.isEnabledFor(payload.notificationType())) {
            return Optional.empty();
        }
        try {
            OutboxEvent event = outboxEvents.findByIdempotencyKey(payload.idempotencyKey())
                    .orElseGet(() -> outboxEvents.save(OutboxEvent.pending(
                            NOTIFICATION_EVENT, json(payload), payload.idempotencyKey())));
            NotificationDelivery delivery = NotificationDelivery.whatsapp(
                    preference.getUserId(),
                    event.getId(),
                    payload.notificationType(),
                    templateResolver.templateKey(payload.notificationType()).name(),
                    "TWILIO",
                    preference.getWhatsappPhoneLast4(),
                    payload.idempotencyKey());
            return Optional.of(deliveries.save(delivery));
        } catch (DataIntegrityViolationException exception) {
            return deliveries.findByIdempotencyKey(payload.idempotencyKey());
        }
    }

    private String json(WhatsAppOutboxPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize notification event.", exception);
        }
    }
}
