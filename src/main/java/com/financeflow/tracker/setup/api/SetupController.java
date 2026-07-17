package com.financeflow.tracker.setup.api;

import org.springframework.security.access.prepost.PreAuthorize;
import com.financeflow.tracker.setup.application.SetupService;
import com.financeflow.tracker.setup.application.SetupService.SetupResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/setup")
public class SetupController {
    private final SetupService service;

    public SetupController(SetupService service) { this.service = service; }

    @GetMapping
    public SetupResponse get() { return service.get(); }
}
