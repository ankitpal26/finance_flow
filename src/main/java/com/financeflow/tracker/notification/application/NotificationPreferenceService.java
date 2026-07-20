package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.audit.application.SecurityAuditService;
import com.financeflow.tracker.audit.domain.AuditResult;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.notification.api.dto.NotificationCapabilityResponse;
import com.financeflow.tracker.notification.api.dto.NotificationPreferenceResponse;
import com.financeflow.tracker.notification.api.dto.NotificationPreferenceUpdateRequest;
import com.financeflow.tracker.notification.api.dto.WhatsAppOptInRequest;
import com.financeflow.tracker.notification.api.dto.WhatsAppTestRequest;
import com.financeflow.tracker.notification.api.dto.WhatsAppTestResponse;
import com.financeflow.tracker.notification.configuration.TwilioWhatsAppProperties;
import com.financeflow.tracker.notification.configuration.WhatsAppNotificationProperties;
import com.financeflow.tracker.notification.domain.NotificationDelivery;
import com.financeflow.tracker.notification.domain.OutboxEventRepository;
import com.financeflow.tracker.notification.domain.UserNotificationPreference;
import com.financeflow.tracker.notification.domain.UserNotificationPreferenceRepository;
import com.financeflow.tracker.notification.domain.WhatsAppPreferenceStatus;
import com.financeflow.tracker.notification.infrastructure.PhoneEncryptionService;
import com.financeflow.tracker.notification.infrastructure.PhoneNumberNormalizer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

@Service
public class NotificationPreferenceService {
    private final UserNotificationPreferenceRepository preferences;
    private final PhoneEncryptionService phoneEncryption;
    private final NotificationOutboxService notificationOutbox;
    private final NotificationDeliveryService deliveryService;
    private final OutboxEventRepository outboxEvents;
    private final SecurityAuditService audit;
    private final WhatsAppTestRateLimiter testRateLimiter;
    private final WhatsAppNotificationProperties whatsappProperties;
    private final TwilioWhatsAppProperties twilioProperties;

    public NotificationPreferenceService(UserNotificationPreferenceRepository preferences,
                                         PhoneEncryptionService phoneEncryption,
                                         NotificationOutboxService notificationOutbox,
                                         NotificationDeliveryService deliveryService,
                                         OutboxEventRepository outboxEvents,
                                         SecurityAuditService audit,
                                         WhatsAppTestRateLimiter testRateLimiter,
                                         WhatsAppNotificationProperties whatsappProperties,
                                         TwilioWhatsAppProperties twilioProperties) {
        this.preferences = preferences;
        this.phoneEncryption = phoneEncryption;
        this.notificationOutbox = notificationOutbox;
        this.deliveryService = deliveryService;
        this.outboxEvents = outboxEvents;
        this.audit = audit;
        this.testRateLimiter = testRateLimiter;
        this.whatsappProperties = whatsappProperties;
        this.twilioProperties = twilioProperties;
    }

    @Transactional(readOnly = true)
    public NotificationCapabilityResponse capabilities() {
        return new NotificationCapabilityResponse(
                whatsappProperties.enabled(),
                whatsappProperties.provider().name(),
                whatsappProperties.sandbox(),
                PhoneNumberNormalizer.maskTwilioAddress(twilioProperties.from()),
                whatsappProperties.sandbox() ? twilioProperties.sandboxJoinCode() : null,
                24
        );
    }

    @Transactional
    public NotificationPreferenceResponse current() {
        UserNotificationPreference preference = getOrCreate(CurrentUser.requireId());
        return response(preference);
    }

    @Transactional
    public NotificationPreferenceResponse optIn(WhatsAppOptInRequest request, RequestMetadata metadata) {
        if (!request.consentAccepted()) {
            throw ApiException.badRequest("WHATSAPP_CONSENT_REQUIRED", "WhatsApp consent must be accepted.");
        }
        validateTimezone(request.timezone());
        UUID userId = CurrentUser.requireId();
        UserNotificationPreference preference = getOrCreate(userId);
        String oldHash = preference.getWhatsappPhoneHash();
        PhoneEncryptionService.EncryptedPhone encrypted = phoneEncryption.encrypt(request.phoneNumber());
        preference.optIn(encrypted.ciphertext(), encrypted.lookupHash(), encrypted.last4(),
                request.consentTextVersion(), request.dailySummaryEnabled(),
                request.dailySummaryTime(), request.timezone(), Instant.now());
        preferences.save(preference);
        audit.record(userId, "WHATSAPP_OPT_IN", AuditResult.SUCCESS, metadata,
                "USER_NOTIFICATION_PREFERENCE", preference.getId().toString(),
                Map.of("preferenceId", preference.getId().toString(), "recipientLast4", encrypted.last4()));
        if (oldHash != null && !oldHash.equals(encrypted.lookupHash())) {
            audit.record(userId, "WHATSAPP_NUMBER_CHANGED", AuditResult.SUCCESS, metadata,
                    "USER_NOTIFICATION_PREFERENCE", preference.getId().toString(),
                    Map.of("preferenceId", preference.getId().toString(), "recipientLast4", encrypted.last4()));
        }
        return response(preference);
    }

    @Transactional
    public NotificationPreferenceResponse update(NotificationPreferenceUpdateRequest request,
                                                 RequestMetadata metadata) {
        validateTimezone(request.timezone());
        UserNotificationPreference preference = getOrCreate(CurrentUser.requireId());
        if (preference.getVersion() != request.version()) {
            throw ApiException.conflict("NOTIFICATION_PREFERENCE_CONFLICT",
                    "Notification preferences changed. Reload and try again.");
        }
        if (request.whatsappEnabled() && preference.getWhatsappPhoneCiphertext() == null) {
            throw ApiException.badRequest("WHATSAPP_NOT_CONFIGURED", "Opt in with a WhatsApp number first.");
        }
        if (request.whatsappEnabled() && preference.getWhatsappStatus() == WhatsAppPreferenceStatus.OPTED_OUT) {
            throw ApiException.conflict("WHATSAPP_ALREADY_OPTED_OUT", "Opt in again before enabling WhatsApp.");
        }
        preference.updateSettings(request.whatsappEnabled(), request.dailySummaryEnabled(), request.dailySummaryTime(),
                request.weeklySummaryEnabled(), request.weeklySummaryDay(), request.weeklySummaryTime(),
                request.budgetAlertEnabled(), request.importAlertEnabled(), request.securityAlertEnabled(),
                request.timezone());
        audit.record(preference.getUserId(), "NOTIFICATION_PREFERENCE_UPDATED", AuditResult.SUCCESS, metadata,
                "USER_NOTIFICATION_PREFERENCE", preference.getId().toString(),
                Map.of("preferenceId", preference.getId().toString()));
        return response(preference);
    }

    @Transactional
    public void optOut(RequestMetadata metadata, String auditType) {
        UserNotificationPreference preference = getOrCreate(CurrentUser.requireId());
        preference.optOut(Instant.now());
        deliveryService.cancelPendingWhatsApp(preference.getUserId());
        outboxEvents.cancelPendingWhatsApp(preference.getUserId());
        audit.record(preference.getUserId(), auditType, AuditResult.SUCCESS, metadata,
                "USER_NOTIFICATION_PREFERENCE", preference.getId().toString(),
                Map.of("preferenceId", preference.getId().toString()));
    }

    @Transactional
    public WhatsAppTestResponse requestTest(WhatsAppTestRequest request, RequestMetadata metadata) {
        UUID userId = CurrentUser.requireId();
        Instant now = Instant.now();
        if (!testRateLimiter.tryAcquire(userId, now)) {
            throw new ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,
                    "WHATSAPP_RATE_LIMITED", "Too many WhatsApp test attempts. Try again later.");
        }
        UserNotificationPreference preference = getOrCreate(userId);
        if (preference.getWhatsappPhoneCiphertext() == null) {
            throw ApiException.badRequest("WHATSAPP_NOT_CONFIGURED", "Opt in with a WhatsApp number first.");
        }
        if (!preference.canSendWhatsApp()) {
            String code = whatsappProperties.sandbox() && preference.getLastInboundAt() == null
                    ? "WHATSAPP_SANDBOX_NOT_JOINED" : "WHATSAPP_NOT_CONFIGURED";
            throw ApiException.badRequest(code, "WhatsApp is not active for this number yet.");
        }
        NotificationDelivery delivery = notificationOutbox.enqueueTest(preference, request.idempotencyKey());
        preference.markTestRequested(now);
        audit.record(userId, "WHATSAPP_TEST_REQUESTED", AuditResult.SUCCESS, metadata,
                "NOTIFICATION_DELIVERY", delivery.getId().toString(),
                Map.of("deliveryId", delivery.getId().toString(), "recipientLast4", preference.getWhatsappPhoneLast4()));
        return new WhatsAppTestResponse(delivery.getId(), delivery.getStatus(), "The test notification was queued.");
    }

    @Transactional
    public void openServiceWindow(String e164Phone, Instant inboundAt) {
        String hash = phoneEncryption.lookupHash(e164Phone);
        preferences.findByWhatsappPhoneHash(hash).ifPresent(preference -> {
            preference.openServiceWindow(inboundAt);
            preferences.save(preference);
        });
    }

    @Transactional
    public void inboundOptOut(String e164Phone) {
        String hash = phoneEncryption.lookupHash(e164Phone);
        preferences.findByWhatsappPhoneHash(hash).ifPresent(preference -> {
            preference.openServiceWindow(Instant.now());
            preference.optOut(Instant.now());
            deliveryService.cancelPendingWhatsApp(preference.getUserId());
            outboxEvents.cancelPendingWhatsApp(preference.getUserId());
            audit.record(preference.getUserId(), "WHATSAPP_INBOUND_OPT_OUT", AuditResult.SUCCESS, null,
                    "USER_NOTIFICATION_PREFERENCE", preference.getId().toString(),
                    Map.of("preferenceId", preference.getId().toString()));
        });
    }

    private UserNotificationPreference getOrCreate(UUID userId) {
        return preferences.findByUserId(userId)
                .orElseGet(() -> preferences.save(UserNotificationPreference.defaults(userId)));
    }

    private NotificationPreferenceResponse response(UserNotificationPreference preference) {
        String masked = null;
        if (preference.getWhatsappPhoneCiphertext() != null) {
            masked = PhoneNumberNormalizer.mask(phoneEncryption.decrypt(preference.getWhatsappPhoneCiphertext()));
        }
        return NotificationPreferenceResponse.from(preference, masked);
    }

    private void validateTimezone(String timezone) {
        try {
            ZoneId.of(timezone);
        } catch (DateTimeException exception) {
            throw ApiException.badRequest("INVALID_TIMEZONE", "Timezone must be a valid IANA timezone identifier.");
        }
    }
}
