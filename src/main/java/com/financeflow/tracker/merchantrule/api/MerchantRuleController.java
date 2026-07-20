package com.financeflow.tracker.merchantrule.api;

import com.financeflow.tracker.common.web.PageResponse;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.merchantrule.api.MerchantRuleDtos.MerchantRulePatchRequest;
import com.financeflow.tracker.merchantrule.api.MerchantRuleDtos.MerchantRuleRequest;
import com.financeflow.tracker.merchantrule.api.MerchantRuleDtos.MerchantRuleResponse;
import com.financeflow.tracker.merchantrule.application.MerchantRuleService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@PreAuthorize("isAuthenticated()")
@RestController
@RequestMapping("/api/v1/merchant-rules")
public class MerchantRuleController {
    private final MerchantRuleService service;

    public MerchantRuleController(MerchantRuleService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<MerchantRuleResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return service.list(page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MerchantRuleResponse create(@Valid @RequestBody MerchantRuleRequest request,
                                       HttpServletRequest httpRequest) {
        return service.create(request, RequestMetadata.from(httpRequest));
    }

    @GetMapping("/{ruleId}")
    public MerchantRuleResponse get(@PathVariable UUID ruleId) {
        return service.get(ruleId);
    }

    @PatchMapping("/{ruleId}")
    public MerchantRuleResponse update(@PathVariable UUID ruleId,
                                       @Valid @RequestBody MerchantRulePatchRequest request,
                                       HttpServletRequest httpRequest) {
        return service.update(ruleId, request, RequestMetadata.from(httpRequest));
    }

    @DeleteMapping("/{ruleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID ruleId, HttpServletRequest httpRequest) {
        service.delete(ruleId, RequestMetadata.from(httpRequest));
    }
}
