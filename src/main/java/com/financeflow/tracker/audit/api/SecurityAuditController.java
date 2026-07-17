package com.financeflow.tracker.audit.api;

import org.springframework.security.access.prepost.PreAuthorize;
import com.financeflow.tracker.audit.application.SecurityAuditService;
import com.financeflow.tracker.audit.application.SecurityAuditService.AuditEventResponse;
import com.financeflow.tracker.common.web.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/security/events")
public class SecurityAuditController {
    private final SecurityAuditService service;

    public SecurityAuditController(SecurityAuditService service) { this.service = service; }

    @GetMapping
    public PageResponse<AuditEventResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return service.currentUserEvents(page, size);
    }
}
