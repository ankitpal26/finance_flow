package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.audit.domain.SecurityAuditEvent;
import com.financeflow.tracker.notification.domain.NotificationType;
import org.springframework.stereotype.Service;

@Service
public class SecurityAlertService {
    private final NotificationOutboxService outbox;

    public SecurityAlertService(NotificationOutboxService outbox) {
        this.outbox = outbox;
    }

    public void login(SecurityAuditEvent event) {
        outbox.enqueueSecurity(event.getActorUserId(), NotificationType.SECURITY_LOGIN_ALERT, event.getId());
    }

    public void passwordChanged(SecurityAuditEvent event) {
        outbox.enqueueSecurity(event.getActorUserId(), NotificationType.PASSWORD_CHANGED_ALERT, event.getId());
    }
}
