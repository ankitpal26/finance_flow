package com.financeflow.tracker.common.security;

import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.security.AppUserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

public final class CurrentUser {
    private CurrentUser() {}

    public static UUID requireId() {
        return optionalId().orElseThrow(() -> ApiException.unauthorized("AUTHENTICATION_REQUIRED", "Authentication is required."));
    }

    public static Optional<UUID> optionalId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) return Optional.empty();
        if (authentication.getPrincipal() instanceof AppUserPrincipal principal) {
            return Optional.of(principal.userId());
        }
        return Optional.empty();
    }

    public static AppUserPrincipal requirePrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AppUserPrincipal principal) {
            return principal;
        }
        throw ApiException.unauthorized("AUTHENTICATION_REQUIRED", "Authentication is required.");
    }
}
