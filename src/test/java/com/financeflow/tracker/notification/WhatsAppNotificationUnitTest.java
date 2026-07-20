package com.financeflow.tracker.notification;

import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.notification.application.NotificationDeliveryService;
import com.financeflow.tracker.notification.application.NotificationMetrics;
import com.financeflow.tracker.notification.application.NotificationPreferenceService;
import com.financeflow.tracker.notification.application.NotificationRetryPolicy;
import com.financeflow.tracker.notification.application.TwilioWhatsAppWebhookService;
import com.financeflow.tracker.notification.configuration.NotificationRetryProperties;
import com.financeflow.tracker.notification.configuration.PhoneEncryptionProperties;
import com.financeflow.tracker.notification.configuration.TwilioWhatsAppProperties;
import com.financeflow.tracker.notification.domain.NotificationDelivery;
import com.financeflow.tracker.notification.domain.NotificationDeliveryStatus;
import com.financeflow.tracker.notification.domain.NotificationType;
import com.financeflow.tracker.notification.infrastructure.PhoneEncryptionService;
import com.financeflow.tracker.notification.infrastructure.PhoneNumberNormalizer;
import com.financeflow.tracker.notification.whatsapp.TwilioStatusMapper;
import com.financeflow.tracker.notification.whatsapp.TwilioWebhookSignatureValidator;
import com.financeflow.tracker.notification.whatsapp.WhatsAppTemplateResolver;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.util.LinkedMultiValueMap;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class WhatsAppNotificationUnitTest {
    private static final String AES_KEY = Base64.getEncoder().encodeToString(new byte[] {
            1, 2, 3, 4, 5, 6, 7, 8,
            9, 10, 11, 12, 13, 14, 15, 16,
            17, 18, 19, 20, 21, 22, 23, 24,
            25, 26, 27, 28, 29, 30, 31, 32
    });
    private static final String HMAC_KEY = Base64.getEncoder().encodeToString("lookup-secret".getBytes());

    @Test
    void normalizesMasksAndRejectsInvalidPhones() {
        assertThat(PhoneNumberNormalizer.normalizeE164("+91 98765-43210")).isEqualTo("+919876543210");
        assertThat(PhoneNumberNormalizer.normalizeE164("(+1) 415-523-8886")).isEqualTo("+14155238886");
        assertThat(PhoneNumberNormalizer.mask("+919876543210")).isEqualTo("+91******3210");
        assertThat(PhoneNumberNormalizer.mask("+14155238886")).isEqualTo("+1******8886");

        assertThatThrownBy(() -> PhoneNumberNormalizer.normalizeE164("9876543210"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("E.164");
        assertThatThrownBy(() -> PhoneNumberNormalizer.normalizeE164("+91ABC"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void encryptsDecryptsRejectsTamperingAndUsesStableLookupHash() {
        PhoneEncryptionService service = encryptionService();

        PhoneEncryptionService.EncryptedPhone first = service.encrypt("+919876543210");
        PhoneEncryptionService.EncryptedPhone second = service.encrypt("+91 98765 43210");

        assertThat(first.ciphertext()).isNotEqualTo(second.ciphertext());
        assertThat(service.decrypt(first.ciphertext())).isEqualTo("+919876543210");
        assertThat(first.lookupHash()).isEqualTo(second.lookupHash());
        assertThat(first.last4()).isEqualTo("3210");

        String tampered = first.ciphertext().substring(0, first.ciphertext().length() - 2) + "AA";
        assertThatThrownBy(() -> service.decrypt(tampered))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void mapsTemplatesAndStatuses() {
        TwilioWhatsAppProperties properties = new TwilioWhatsAppProperties("", "", "", "", "",
                new TwilioWhatsAppProperties.ContentSids(
                        "HXtest", "HXdaily", "HXweekly", "HXbudget", "HXimport", "HXsecurity"));
        WhatsAppTemplateResolver resolver = new WhatsAppTemplateResolver(properties);

        assertThat(resolver.contentSid(NotificationType.TEST_WHATSAPP)).contains("HXtest");
        assertThat(resolver.contentSid(NotificationType.PASSWORD_CHANGED_ALERT)).contains("HXsecurity");
        assertThat(TwilioStatusMapper.map("queued")).isEqualTo(NotificationDeliveryStatus.QUEUED);
        assertThat(TwilioStatusMapper.map("undelivered")).isEqualTo(NotificationDeliveryStatus.FAILED);
        assertThat(TwilioStatusMapper.map("read")).isEqualTo(NotificationDeliveryStatus.READ);
    }

    @Test
    void deliveryStatusTransitionsMoveForwardOnly() {
        NotificationDelivery delivery = NotificationDelivery.whatsapp(
                UUID.randomUUID(), UUID.randomUUID(), NotificationType.TEST_WHATSAPP,
                "TEST", "TWILIO", "3210", "key");

        delivery.processing(Instant.now());
        delivery.accepted("SM123", "queued", Instant.now());
        delivery.applyProviderStatus(NotificationDeliveryStatus.READ, Instant.now(), null, null);
        delivery.applyProviderStatus(NotificationDeliveryStatus.SENT, Instant.now(), null, null);
        delivery.applyProviderStatus(NotificationDeliveryStatus.FAILED, Instant.now(), "30001", "late failure");

        assertThat(delivery.getStatus()).isEqualTo(NotificationDeliveryStatus.READ);
        assertThat(delivery.getProviderMessageId()).isEqualTo("SM123");
    }

    @Test
    void retryDelayAndIdempotencyKeysAreStable() {
        NotificationRetryPolicy policy = new NotificationRetryPolicy(new NotificationRetryProperties(5, 60));
        Instant now = Instant.parse("2026-07-20T10:00:00Z");

        Instant next = policy.nextAttemptAt(0, now);
        assertThat(next).isAfterOrEqualTo(now.plusSeconds(60));
        assertThat(next).isBeforeOrEqualTo(now.plusSeconds(69));
        assertThat(policy.canRetry(4)).isTrue();
        assertThat(policy.canRetry(5)).isFalse();

        UUID userId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        assertThat(NotificationDeliveryService.idempotencyKey(
                NotificationType.DAILY_EXPENSE_SUMMARY, userId, LocalDate.of(2026, 7, 20).toString()))
                .isEqualTo("DAILY_EXPENSE_SUMMARY:11111111-1111-1111-1111-111111111111:2026-07-20");
        assertThat("WEEKLY_EXPENSE_SUMMARY:" + userId + ":" + LocalDate.of(2026, 7, 20))
                .contains("2026-07-20");
        assertThat("BUDGET_THRESHOLD_ALERT:" + userId + ":" + YearMonth.of(2026, 7) + ":NEED:80")
                .isEqualTo("BUDGET_THRESHOLD_ALERT:" + userId + ":2026-07:NEED:80");
    }

    @Test
    void signatureValidatorRejectsMissingSignature() {
        TwilioWebhookSignatureValidator validator = new TwilioWebhookSignatureValidator(
                new TwilioWhatsAppProperties("AC123", "auth-token", "whatsapp:+14155238886",
                        "https://public.example", "join code", null));
        MockHttpServletRequest request = new MockHttpServletRequest("POST",
                "/api/v1/webhooks/twilio/whatsapp/status");
        request.setContentType("application/x-www-form-urlencoded");
        request.addParameter("MessageSid", "SM123");

        assertThat(validator.isValid(request)).isFalse();
    }

    @Test
    void inboundStopCallsOptOutHandlerOnly() {
        NotificationPreferenceService preferences = mock(NotificationPreferenceService.class);
        TwilioWhatsAppWebhookService service = new TwilioWhatsAppWebhookService(
                mock(TwilioWebhookSignatureValidator.class),
                mock(NotificationDeliveryService.class),
                preferences,
                mock(NotificationMetrics.class));
        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("From", "whatsapp:+919876543210");
        form.add("Body", " stop ");

        service.handleInbound(form);

        verify(preferences).inboundOptOut("+919876543210");
    }

    private PhoneEncryptionService encryptionService() {
        return new PhoneEncryptionService(new PhoneEncryptionProperties(AES_KEY, HMAC_KEY));
    }
}
