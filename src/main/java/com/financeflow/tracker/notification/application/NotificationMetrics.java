package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.notification.domain.NotificationDeliveryRepository;
import com.financeflow.tracker.notification.domain.NotificationDeliveryStatus;
import com.financeflow.tracker.notification.domain.OutboxEventRepository;
import com.financeflow.tracker.notification.domain.OutboxStatus;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class NotificationMetrics {
    private final MeterRegistry registry;

    public NotificationMetrics(MeterRegistry registry, NotificationDeliveryRepository deliveries,
                               OutboxEventRepository outboxEvents) {
        this.registry = registry;
        registry.gauge("notification.outbox.pending", outboxEvents,
                repository -> repository.countByStatus(OutboxStatus.PENDING));
    }

    public void whatsappAccepted() { registry.counter("notification.whatsapp.accepted").increment(); }
    public void whatsappSent() { registry.counter("notification.whatsapp.sent").increment(); }
    public void whatsappDelivered() { registry.counter("notification.whatsapp.delivered").increment(); }
    public void whatsappRead() { registry.counter("notification.whatsapp.read").increment(); }
    public void whatsappFailed() { registry.counter("notification.whatsapp.failed").increment(); }
    public void whatsappRetry() { registry.counter("notification.whatsapp.retry").increment(); }
    public void invalidWebhookSignature() { registry.counter("notification.webhook.invalid_signature").increment(); }
}
