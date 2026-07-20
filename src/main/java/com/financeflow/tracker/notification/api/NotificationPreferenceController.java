package com.financeflow.tracker.notification.api;

import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.notification.api.dto.NotificationCapabilityResponse;
import com.financeflow.tracker.notification.api.dto.NotificationPreferenceResponse;
import com.financeflow.tracker.notification.api.dto.NotificationPreferenceUpdateRequest;
import com.financeflow.tracker.notification.api.dto.WhatsAppOptInRequest;
import com.financeflow.tracker.notification.api.dto.WhatsAppTestRequest;
import com.financeflow.tracker.notification.api.dto.WhatsAppTestResponse;
import com.financeflow.tracker.notification.application.NotificationPreferenceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("isAuthenticated()")
@RestController
public class NotificationPreferenceController {
    private final NotificationPreferenceService service;

    public NotificationPreferenceController(NotificationPreferenceService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/notification-capabilities")
    public NotificationCapabilityResponse capabilities() {
        return service.capabilities();
    }

    @GetMapping("/api/v1/notification-preferences")
    public NotificationPreferenceResponse current() {
        return service.current();
    }

    @PutMapping("/api/v1/notification-preferences")
    public NotificationPreferenceResponse update(@Valid @RequestBody NotificationPreferenceUpdateRequest request,
                                                 HttpServletRequest httpRequest) {
        return service.update(request, RequestMetadata.from(httpRequest));
    }

    @PostMapping("/api/v1/notification-preferences/whatsapp/opt-in")
    public NotificationPreferenceResponse optIn(@Valid @RequestBody WhatsAppOptInRequest request,
                                                HttpServletRequest httpRequest) {
        return service.optIn(request, RequestMetadata.from(httpRequest));
    }

    @PostMapping("/api/v1/notification-preferences/whatsapp/opt-out")
    public void optOut(HttpServletRequest httpRequest) {
        service.optOut(RequestMetadata.from(httpRequest), "WHATSAPP_OPT_OUT");
    }

    @PostMapping("/api/v1/notification-preferences/whatsapp/test")
    public WhatsAppTestResponse test(@Valid @RequestBody WhatsAppTestRequest request,
                                     HttpServletRequest httpRequest) {
        return service.requestTest(request, RequestMetadata.from(httpRequest));
    }
}
