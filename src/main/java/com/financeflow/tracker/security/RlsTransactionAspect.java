package com.financeflow.tracker.security;

import com.financeflow.tracker.common.security.CurrentUser;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RlsTransactionAspect {
    private final RlsTenantService tenantService;

    public RlsTransactionAspect(RlsTenantService tenantService) {
        this.tenantService = tenantService;
    }

    @Around("@annotation(org.springframework.transaction.annotation.Transactional) || " +
            "@within(org.springframework.transaction.annotation.Transactional)")
    public Object applyTenantContext(ProceedingJoinPoint joinPoint) throws Throwable {
        CurrentUser.optionalId().ifPresent(tenantService::apply);
        return joinPoint.proceed();
    }
}
