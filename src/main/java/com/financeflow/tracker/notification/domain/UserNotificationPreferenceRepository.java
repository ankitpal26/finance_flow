package com.financeflow.tracker.notification.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserNotificationPreferenceRepository extends JpaRepository<UserNotificationPreference, UUID> {
    Optional<UserNotificationPreference> findByUserId(UUID userId);
    Optional<UserNotificationPreference> findByWhatsappPhoneHash(String whatsappPhoneHash);

    List<UserNotificationPreference> findAllByWhatsappEnabledTrueAndWhatsappStatusAndDailySummaryEnabledTrue(
            WhatsAppPreferenceStatus status);

    List<UserNotificationPreference> findAllByWhatsappEnabledTrueAndWhatsappStatusAndWeeklySummaryEnabledTrue(
            WhatsAppPreferenceStatus status);
}
