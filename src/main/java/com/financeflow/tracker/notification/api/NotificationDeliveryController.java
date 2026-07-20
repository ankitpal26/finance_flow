package com.financeflow.tracker.notification.api;

import com.financeflow.tracker.common.web.PageResponse;
import com.financeflow.tracker.notification.api.dto.NotificationDeliveryResponse;
import com.financeflow.tracker.notification.application.NotificationDeliveryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/notification-deliveries")
public class NotificationDeliveryController {
    private final NotificationDeliveryService service;

    public NotificationDeliveryController(NotificationDeliveryService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<NotificationDeliveryResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return service.currentUserHistory(page, size);
    }

    @GetMapping("/{deliveryId}")
    public NotificationDeliveryResponse get(@PathVariable UUID deliveryId) {
        return service.currentUserDelivery(deliveryId);
    }
}
