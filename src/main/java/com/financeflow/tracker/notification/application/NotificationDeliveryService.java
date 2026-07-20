package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.common.web.PageResponse;
import com.financeflow.tracker.notification.api.dto.NotificationDeliveryResponse;
import com.financeflow.tracker.notification.domain.NotificationDelivery;
import com.financeflow.tracker.notification.domain.NotificationDeliveryRepository;
import com.financeflow.tracker.notification.domain.NotificationDeliveryStatus;
import com.financeflow.tracker.notification.domain.NotificationType;
import com.financeflow.tracker.notification.whatsapp.TwilioStatusMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class NotificationDeliveryService {
    private final NotificationDeliveryRepository deliveries;
    private final NotificationMetrics metrics;

    public NotificationDeliveryService(NotificationDeliveryRepository deliveries, NotificationMetrics metrics) {
        this.deliveries = deliveries;
        this.metrics = metrics;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationDeliveryResponse> currentUserHistory(int page, int size) {
        UUID userId = CurrentUser.requireId();
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(deliveries.findAllByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(Math.max(page, 0), safeSize)).map(NotificationDeliveryResponse::from));
    }

    @Transactional(readOnly = true)
    public NotificationDeliveryResponse currentUserDelivery(UUID deliveryId) {
        UUID userId = CurrentUser.requireId();
        return deliveries.findByIdAndUserId(deliveryId, userId)
                .map(NotificationDeliveryResponse::from)
                .orElseThrow(() -> ApiException.notFound("NOTIFICATION_DELIVERY_NOT_FOUND",
                        "Notification delivery was not found."));
    }

    @Transactional(readOnly = true)
    public Optional<NotificationDelivery> findByIdempotencyKey(String idempotencyKey) {
        return deliveries.findByIdempotencyKey(idempotencyKey);
    }

    @Transactional
    public NotificationDelivery save(NotificationDelivery delivery) {
        return deliveries.save(delivery);
    }

    @Transactional
    public NotificationDelivery start(UUID deliveryId, Instant now) {
        NotificationDelivery delivery = deliveries.findById(deliveryId)
                .orElseThrow(() -> ApiException.notFound("NOTIFICATION_DELIVERY_NOT_FOUND",
                        "Notification delivery was not found."));
        delivery.processing(now);
        return delivery;
    }

    @Transactional
    public void markAccepted(UUID deliveryId, String providerMessageId, String providerStatus, Instant acceptedAt) {
        NotificationDelivery delivery = deliveries.findById(deliveryId)
                .orElseThrow(() -> ApiException.notFound("NOTIFICATION_DELIVERY_NOT_FOUND",
                        "Notification delivery was not found."));
        delivery.accepted(providerMessageId, providerStatus, acceptedAt);
        metrics.whatsappAccepted();
    }

    @Transactional
    public void markRetry(UUID deliveryId, String code, String message, Instant nextAttemptAt) {
        deliveries.findById(deliveryId).ifPresent(delivery -> delivery.retry(code, message, nextAttemptAt));
        metrics.whatsappRetry();
    }

    @Transactional
    public void markFailed(UUID deliveryId, String code, String message, Instant now) {
        deliveries.findById(deliveryId).ifPresent(delivery -> {
            delivery.fail(code, message, now);
            metrics.whatsappFailed();
        });
    }

    @Transactional
    public void applyTwilioStatus(String providerMessageId, String status, String errorCode, String errorMessage) {
        NotificationDelivery delivery = deliveries.findByProviderAndProviderMessageId("TWILIO", providerMessageId)
                .orElseThrow(() -> ApiException.notFound("NOTIFICATION_DELIVERY_NOT_FOUND",
                        "Notification delivery was not found."));
        NotificationDeliveryStatus mapped = TwilioStatusMapper.map(status);
        delivery.applyProviderStatus(mapped, Instant.now(), sanitize(errorCode, 100), sanitize(errorMessage, 500));
        if (mapped == NotificationDeliveryStatus.SENT) metrics.whatsappSent();
        if (mapped == NotificationDeliveryStatus.DELIVERED) metrics.whatsappDelivered();
        if (mapped == NotificationDeliveryStatus.READ) metrics.whatsappRead();
        if (mapped == NotificationDeliveryStatus.FAILED) metrics.whatsappFailed();
    }

    @Transactional
    public int cancelPendingWhatsApp(UUID userId) {
        return deliveries.cancelPendingWhatsApp(userId);
    }

    public static String idempotencyKey(NotificationType type, UUID userId, String suffix) {
        return type.name() + ":" + userId + ":" + suffix;
    }

    private String sanitize(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String stripped = value.replace('\n', ' ').replace('\r', ' ').strip();
        return stripped.length() <= max ? stripped : stripped.substring(0, max);
    }
}
