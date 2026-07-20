package com.financeflow.tracker.notification.application;

import com.financeflow.tracker.notification.application.EmailOutboxService.EmailPayload;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class EmailNotificationSender {
    private final JavaMailSender mailSender;
    private final String from;

    public EmailNotificationSender(JavaMailSender mailSender,
                                   @Value("${app.mail-from:noreply@financeflow.local}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    public void send(String type, EmailPayload payload) {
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
