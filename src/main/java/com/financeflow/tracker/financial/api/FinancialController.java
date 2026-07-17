package com.financeflow.tracker.financial.api;

import org.springframework.security.access.prepost.PreAuthorize;
import com.financeflow.tracker.financial.api.FinancialDtos.AnnualPlanRequest;
import com.financeflow.tracker.financial.api.FinancialDtos.AnnualPlanResponse;
import com.financeflow.tracker.financial.api.FinancialDtos.FinancialSettingsRequest;
import com.financeflow.tracker.financial.api.FinancialDtos.FinancialSettingsResponse;
import com.financeflow.tracker.financial.application.FinancialPlanService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1")
public class FinancialController {
    private final FinancialPlanService service;

    public FinancialController(FinancialPlanService service) { this.service = service; }

    @GetMapping("/financial-settings")
    public FinancialSettingsResponse getSettings() { return service.getSettings(); }

    @PutMapping("/financial-settings")
    public FinancialSettingsResponse updateSettings(@Valid @RequestBody FinancialSettingsRequest request) {
        return service.updateSettings(request);
    }

    @GetMapping("/annual-plans")
    public List<AnnualPlanResponse> project(
            @RequestParam(required = false) Integer startYear,
            @RequestParam(defaultValue = "5") int count) {
        return service.project(startYear == null ? java.time.Year.now().getValue() : startYear, count);
    }

    @GetMapping("/annual-plans/{year}")
    public AnnualPlanResponse getPlan(@PathVariable int year) { return service.getAnnualPlan(year); }

    @PutMapping("/annual-plans/{year}")
    public AnnualPlanResponse putPlan(@PathVariable int year, @Valid @RequestBody AnnualPlanRequest request) {
        return service.upsertAnnualPlan(year, request);
    }

    @PostMapping("/annual-plans/regenerate")
    public List<AnnualPlanResponse> regenerate(
            @RequestParam(required = false) Integer startYear,
            @RequestParam(defaultValue = "5") int count) {
        return service.regenerateProjected(startYear == null ? java.time.Year.now().getValue() : startYear, count);
    }
}
