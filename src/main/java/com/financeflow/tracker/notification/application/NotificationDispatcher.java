package com.financeflow.tracker.notification.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.financeflow.tracker.notification.configuration.TwilioWhatsAppProperties;
import com.financeflow.tracker.notification.configuration.WhatsAppNotificationProperties;
import com.financeflow.tracker.notification.domain.NotificationDelivery;
import com.financeflow.tracker.notification.domain.NotificationDeliveryStatus;
import com.financeflow.tracker.notification.domain.NotificationType;
import com.financeflow.tracker.notification.domain.OutboxEvent;
import com.financeflow.tracker.notification.domain.UserNotificationPreference;
import com.financeflow.tracker.notification.domain.UserNotificationPreferenceRepository;
import com.financeflow.tracker.notification.infrastructure.PhoneEncryptionService;
import com.financeflow.tracker.notification.whatsapp.WhatsAppNotificationProvider;
import com.financeflow.tracker.notification.whatsapp.WhatsAppProviderException;
import com.financeflow.tracker.notification.whatsapp.WhatsAppSendCommand;
import com.financeflow.tracker.notification.whatsapp.WhatsAppSendMode;
import com.financeflow.tracker.notification.whatsapp.WhatsAppSendResult;
import com.financeflow.tracker.notification.whatsapp.WhatsAppTemplateKey;
import com.financeflow.tracker.notification.whatsapp.WhatsAppTemplateResolver;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;

@Service
public class NotificationDispatcher {
    private final ObjectMapper objectMapper;
    private final EmailNotificationSender emailSender;
    private final UserNotificationPreferenceRepository preferences;
    private final NotificationDeliveryService deliveries;
    private final PhoneEncryptionService phoneEncryption;
    private final WhatsAppTemplateResolver templateResolver;
    private final WhatsAppMessageRenderer messageRenderer;
    private final WhatsAppNotificationProvider whatsAppProvider;
    private final WhatsAppNotificationProperties whatsappProperties;
    private final TwilioWhatsAppProperties twilioProperties;
    private final NotificationRetryPolicy retryPolicy;

    public NotificationDispatcher(ObjectMapper objectMapper,
                                  EmailNotificationSender emailSender,
                                  UserNotificationPreferenceRepository preferences,
                                  NotificationDeliveryService deliveries,
                                  PhoneEncryptionService phoneEncryption,
                                  WhatsAppTemplateResolver templateResolver,
                                  WhatsAppMessageRenderer messageRenderer,
                                  WhatsAppNotificationProvider whatsAppProvider,
                                  WhatsAppNotificationProperties whatsappProperties,
                                  TwilioWhatsAppProperties twilioProperties,
                                  NotificationRetryPolicy retryPolicy) {
        this.objectMapper = objectMapper;
        this.emailSender = emailSender;
        this.preferences = preferences;
        this.deliveries = deliveries;
        this.phoneEncryption = phoneEncryption;
        this.templateResolver = templateResolver;
        this.messageRenderer = messageRenderer;
        this.whatsAppProvider = whatsAppProvider;
        this.whatsappProperties = whatsappProperties;
        this.twilioProperties = twilioProperties;
        this.retryPolicy = retryPolicy;
    }

    public DispatchResult dispatch(OutboxEvent event) throws Exception {
        if (EmailOutboxService.VERIFICATION.equals(event.getEventType())
                || EmailOutboxService.PASSWORD_RESET.equals(event.getEventType())) {
            EmailOutboxService.EmailPayload payload =
                    objectMapper.readValue(event.getPayloadJson(), EmailOutboxService.EmailPayload.class);
            emailSender.send(event.getEventType(), payload);
            return DispatchResult.successful();
        }
        WhatsAppOutboxPayload payload = objectMapper.readValue(event.getPayloadJson(), WhatsAppOutboxPayload.class);
        if (payload.channel() == null || payload.channel() != com.financeflow.tracker.notification.domain.NotificationChannel.WHATSAPP) {
            return DispatchResult.failed("UNSUPPORTED_OUTBOX_EVENT", "Unsupported outbox event type: " + event.getEventType());
        }
        return dispatchWhatsApp(event, payload);
    }

    private DispatchResult dispatchWhatsApp(OutboxEvent event, WhatsAppOutboxPayload payload) {
        Optional<NotificationDelivery> maybeDelivery = deliveries.findByIdempotencyKey(payload.idempotencyKey());
        if (maybeDelivery.isEmpty()) {
            return DispatchResult.failed("NOTIFICATION_DELIVERY_NOT_FOUND", "Notification delivery was not found.");
        }
        if (maybeDelivery.get().getProviderMessageId() != null
                && maybeDelivery.get().getStatus() != NotificationDeliveryStatus.FAILED
                && maybeDelivery.get().getStatus() != NotificationDeliveryStatus.CANCELLED) {
            return DispatchResult.successful();
        }
        NotificationDelivery delivery = deliveries.start(maybeDelivery.get().getId(), Instant.now());
        UserNotificationPreference preference = preferences.findByUserId(payload.userId()).orElse(null);
        DispatchResult guard = validateSendAllowed(preference, payload.notificationType(), delivery);
        if (guard != null) return guard;

        WhatsAppRenderedMessage rendered = messageRenderer.render(payload, preference.getTimezone());
        WhatsAppTemplateKey templateKey = rendered.templateKey();
        Optional<String> contentSid = templateResolver.contentSid(payload.notificationType());
        WhatsAppSendMode mode;
        String resolvedContentSid = null;
        if (contentSid.isPresent()) {
            mode = WhatsAppSendMode.CONTENT_TEMPLATE;
            resolvedContentSid = contentSid.get();
        } else if (preference.serviceWindowOpen(Instant.now()) && whatsappProperties.allowFreeformInServiceWindow()) {
            mode = WhatsAppSendMode.FREEFORM;
        } else {
            String code = whatsappProperties.sandbox() && preference.getLastInboundAt() == null
                    ? "WHATSAPP_SANDBOX_NOT_JOINED" : "WHATSAPP_TEMPLATE_REQUIRED";
            deliveries.markFailed(delivery.getId(), code,
                    "A WhatsApp Content SID is required when the service window is closed.", Instant.now());
            preference.markDeliveryFailure();
            preferences.save(preference);
            return DispatchResult.failed(code, "A WhatsApp Content SID is required when the service window is closed.");
        }

        try {
            String e164 = phoneEncryption.decrypt(preference.getWhatsappPhoneCiphertext());
            WhatsAppSendCommand command = new WhatsAppSendCommand(
                    e164,
                    mode,
                    templateKey,
                    resolvedContentSid,
                    rendered.templateVariables(),
                    rendered.freeformBody(),
                    twilioProperties.statusCallbackUrl(),
                    payload.idempotencyKey()
            );
            WhatsAppSendResult result = whatsAppProvider.send(command);
            deliveries.markAccepted(delivery.getId(), result.providerMessageId(), result.providerStatus(), result.acceptedAt());
            return DispatchResult.successful();
        } catch (WhatsAppProviderException exception) {
            return handleProviderException(event, delivery, exception);
        } catch (RuntimeException exception) {
            WhatsAppProviderException wrapped = new WhatsAppProviderException(
                    "WHATSAPP_PROVIDER_UNAVAILABLE", "WhatsApp provider call failed.", true, exception);
            return handleProviderException(event, delivery, wrapped);
        }
    }

    private DispatchResult validateSendAllowed(UserNotificationPreference preference, NotificationType type,
                                               NotificationDelivery delivery) {
        if (!whatsappProperties.enabled()) {
            deliveries.markFailed(delivery.getId(), "WHATSAPP_DISABLED", "WhatsApp notifications are disabled.", Instant.now());
            return DispatchResult.failed("WHATSAPP_DISABLED", "WhatsApp notifications are disabled.");
        }
        if (preference == null || preference.getWhatsappPhoneCiphertext() == null) {
            deliveries.markFailed(delivery.getId(), "WHATSAPP_NOT_CONFIGURED", "WhatsApp is not configured.", Instant.now());
            return DispatchResult.failed("WHATSAPP_NOT_CONFIGURED", "WhatsApp is not configured.");
        }
        if (!preference.canSendWhatsApp()) {
            deliveries.markFailed(delivery.getId(), "WHATSAPP_NOT_CONFIGURED", "WhatsApp preference does not allow sending.", Instant.now());
            return DispatchResult.failed("WHATSAPP_NOT_CONFIGURED", "WhatsApp preference does not allow sending.");
        }
        if (!preference.isEnabledFor(type)) {
            deliveries.markFailed(delivery.getId(), "WHATSAPP_DISABLED", "This WhatsApp notification type is disabled.", Instant.now());
            return DispatchResult.failed("WHATSAPP_DISABLED", "This WhatsApp notification type is disabled.");
        }
        return null;
    }

    private DispatchResult handleProviderException(OutboxEvent event, NotificationDelivery delivery,
                                                   WhatsAppProviderException exception) {
        Instant now = Instant.now();
        if (exception.isRetryable() && retryPolicy.canRetry(event.getAttempts() + 1)) {
            Instant next = retryPolicy.nextAttemptAt(event.getAttempts(), now);
            deliveries.markRetry(delivery.getId(), exception.getErrorCode(), exception.getMessage(), next);
            return DispatchResult.retry(exception.getErrorCode(), exception.getMessage(), next);
        }
        deliveries.markFailed(delivery.getId(), exception.getErrorCode(), exception.getMessage(), now);
        preferences.findByUserId(delivery.getUserId()).ifPresent(preference -> {
            preference.markDeliveryFailure();
            preferences.save(preference);
        });
        return DispatchResult.failed(exception.getErrorCode(), exception.getMessage());
    }
}
