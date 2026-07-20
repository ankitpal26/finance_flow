package com.financeflow.tracker.notification.domain;

import com.financeflow.tracker.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "user_notification_preference")
public class UserNotificationPreference extends BaseEntity {
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "whatsapp_phone_ciphertext", columnDefinition = "text")
    private String whatsappPhoneCiphertext;

    @Column(name = "whatsapp_phone_hash", length = 64, columnDefinition = "char(64)")
    private String whatsappPhoneHash;

    @Column(name = "whatsapp_phone_last4", length = 4)
    private String whatsappPhoneLast4;

    @Enumerated(EnumType.STRING)
    @Column(name = "whatsapp_status", nullable = false, length = 30)
    private WhatsAppPreferenceStatus whatsappStatus;

    @Column(name = "whatsapp_enabled", nullable = false)
    private boolean whatsappEnabled;

    @Column(name = "daily_summary_enabled", nullable = false)
    private boolean dailySummaryEnabled;

    @Column(name = "weekly_summary_enabled", nullable = false)
    private boolean weeklySummaryEnabled;

    @Column(name = "budget_alert_enabled", nullable = false)
    private boolean budgetAlertEnabled;

    @Column(name = "import_alert_enabled", nullable = false)
    private boolean importAlertEnabled;

    @Column(name = "security_alert_enabled", nullable = false)
    private boolean securityAlertEnabled;

    @Column(name = "daily_summary_time")
    private LocalTime dailySummaryTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "weekly_summary_day", length = 10)
    private DayOfWeek weeklySummaryDay;

    @Column(name = "weekly_summary_time")
    private LocalTime weeklySummaryTime;

    @Column(nullable = false, length = 50)
    private String timezone;

    @Column(name = "whatsapp_opted_in_at")
    private Instant whatsappOptedInAt;

    @Column(name = "whatsapp_opt_in_source", length = 50)
    private String whatsappOptInSource;

    @Column(name = "consent_text_version", length = 50)
    private String consentTextVersion;

    @Column(name = "whatsapp_opted_out_at")
    private Instant whatsappOptedOutAt;

    @Column(name = "last_inbound_at")
    private Instant lastInboundAt;

    @Column(name = "service_window_expires_at")
    private Instant serviceWindowExpiresAt;

    @Column(name = "last_test_message_at")
    private Instant lastTestMessageAt;

    protected UserNotificationPreference() {}

    public static UserNotificationPreference defaults(UUID userId) {
        UserNotificationPreference preference = new UserNotificationPreference();
        preference.userId = userId;
        preference.whatsappStatus = WhatsAppPreferenceStatus.NOT_CONFIGURED;
        preference.whatsappEnabled = false;
        preference.dailySummaryEnabled = false;
        preference.weeklySummaryEnabled = false;
        preference.budgetAlertEnabled = true;
        preference.importAlertEnabled = true;
        preference.securityAlertEnabled = true;
        preference.dailySummaryTime = LocalTime.of(21, 0);
        preference.weeklySummaryDay = DayOfWeek.SUNDAY;
        preference.weeklySummaryTime = LocalTime.of(20, 0);
        preference.timezone = "Asia/Kolkata";
        return preference;
    }

    public void optIn(String ciphertext, String phoneHash, String last4, String consentVersion,
                      boolean dailyEnabled, LocalTime dailyTime, String timezone, Instant now) {
        boolean changedNumber = this.whatsappPhoneHash != null && !this.whatsappPhoneHash.equals(phoneHash);
        this.whatsappPhoneCiphertext = ciphertext;
        this.whatsappPhoneHash = phoneHash;
        this.whatsappPhoneLast4 = last4;
        this.whatsappStatus = WhatsAppPreferenceStatus.PENDING;
        this.whatsappEnabled = true;
        this.dailySummaryEnabled = dailyEnabled;
        if (dailyTime != null) this.dailySummaryTime = dailyTime;
        this.timezone = timezone;
        this.whatsappOptedInAt = now;
        this.whatsappOptInSource = "API";
        this.consentTextVersion = consentVersion;
        this.whatsappOptedOutAt = null;
        if (changedNumber) {
            this.lastInboundAt = null;
            this.serviceWindowExpiresAt = null;
        }
    }

    public void updateSettings(boolean whatsappEnabled, boolean dailySummaryEnabled, LocalTime dailySummaryTime,
                               boolean weeklySummaryEnabled, DayOfWeek weeklySummaryDay, LocalTime weeklySummaryTime,
                               boolean budgetAlertEnabled, boolean importAlertEnabled,
                               boolean securityAlertEnabled, String timezone) {
        this.whatsappEnabled = whatsappEnabled;
        this.dailySummaryEnabled = dailySummaryEnabled;
        this.dailySummaryTime = dailySummaryTime;
        this.weeklySummaryEnabled = weeklySummaryEnabled;
        this.weeklySummaryDay = weeklySummaryDay;
        this.weeklySummaryTime = weeklySummaryTime;
        this.budgetAlertEnabled = budgetAlertEnabled;
        this.importAlertEnabled = importAlertEnabled;
        this.securityAlertEnabled = securityAlertEnabled;
        this.timezone = timezone;
    }

    public void optOut(Instant now) {
        this.whatsappEnabled = false;
        this.whatsappStatus = WhatsAppPreferenceStatus.OPTED_OUT;
        this.whatsappOptedOutAt = now;
    }

    public void openServiceWindow(Instant inboundAt) {
        this.lastInboundAt = inboundAt;
        this.serviceWindowExpiresAt = inboundAt.plus(Duration.ofHours(24));
        if (this.whatsappPhoneHash != null && this.whatsappStatus == WhatsAppPreferenceStatus.PENDING) {
            this.whatsappStatus = WhatsAppPreferenceStatus.ACTIVE;
        }
    }

    public void markTestRequested(Instant now) {
        this.lastTestMessageAt = now;
    }

    public void markDeliveryFailure() {
        if (this.whatsappStatus != WhatsAppPreferenceStatus.OPTED_OUT) {
            this.whatsappStatus = WhatsAppPreferenceStatus.DELIVERY_FAILED;
        }
    }

    public boolean serviceWindowOpen(Instant now) {
        return serviceWindowExpiresAt != null && serviceWindowExpiresAt.isAfter(now);
    }

    public boolean canSendWhatsApp() {
        return whatsappEnabled && whatsappPhoneCiphertext != null
                && whatsappStatus == WhatsAppPreferenceStatus.ACTIVE;
    }

    public boolean isEnabledFor(NotificationType type) {
        return switch (type) {
            case TEST_WHATSAPP -> true;
            case DAILY_EXPENSE_SUMMARY -> dailySummaryEnabled;
            case WEEKLY_EXPENSE_SUMMARY -> weeklySummaryEnabled;
            case BUDGET_THRESHOLD_ALERT -> budgetAlertEnabled;
            case IMPORT_REVIEW_READY -> importAlertEnabled;
            case SECURITY_LOGIN_ALERT, PASSWORD_CHANGED_ALERT -> securityAlertEnabled;
        };
    }

    public UUID getUserId() { return userId; }
    public String getWhatsappPhoneCiphertext() { return whatsappPhoneCiphertext; }
    public String getWhatsappPhoneHash() { return whatsappPhoneHash; }
    public String getWhatsappPhoneLast4() { return whatsappPhoneLast4; }
    public WhatsAppPreferenceStatus getWhatsappStatus() { return whatsappStatus; }
    public boolean isWhatsappEnabled() { return whatsappEnabled; }
    public boolean isDailySummaryEnabled() { return dailySummaryEnabled; }
    public boolean isWeeklySummaryEnabled() { return weeklySummaryEnabled; }
    public boolean isBudgetAlertEnabled() { return budgetAlertEnabled; }
    public boolean isImportAlertEnabled() { return importAlertEnabled; }
    public boolean isSecurityAlertEnabled() { return securityAlertEnabled; }
    public LocalTime getDailySummaryTime() { return dailySummaryTime; }
    public DayOfWeek getWeeklySummaryDay() { return weeklySummaryDay; }
    public LocalTime getWeeklySummaryTime() { return weeklySummaryTime; }
    public String getTimezone() { return timezone; }
    public Instant getWhatsappOptedInAt() { return whatsappOptedInAt; }
    public String getConsentTextVersion() { return consentTextVersion; }
    public Instant getWhatsappOptedOutAt() { return whatsappOptedOutAt; }
    public Instant getLastInboundAt() { return lastInboundAt; }
    public Instant getServiceWindowExpiresAt() { return serviceWindowExpiresAt; }
    public Instant getLastTestMessageAt() { return lastTestMessageAt; }
}
