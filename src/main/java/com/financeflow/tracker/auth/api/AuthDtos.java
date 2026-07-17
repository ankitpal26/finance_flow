package com.financeflow.tracker.auth.api;

import com.financeflow.tracker.user.domain.AppUser;
import com.financeflow.tracker.user.domain.UserRole;
import com.financeflow.tracker.user.domain.UserStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 320) String email,
            @NotBlank @Size(min = 2, max = 120) String displayName,
            @NotBlank @Size(min = 12, max = 128) String password
    ) {}

    public record LoginRequest(
            @NotBlank @Email @Size(max = 320) String email,
            @NotBlank @Size(max = 128) String password
    ) {}

    public record TokenRequest(@NotBlank @Size(max = 200) String token) {}

    public record EmailRequest(@NotBlank @Email @Size(max = 320) String email) {}

    public record ResetPasswordRequest(
            @NotBlank @Size(max = 200) String token,
            @NotBlank @Size(min = 12, max = 128) String newPassword
    ) {}

    public record ChangePasswordRequest(
            @NotBlank @Size(max = 128) String currentPassword,
            @NotBlank @Size(min = 12, max = 128) String newPassword
    ) {}

    public record MessageResponse(String message) {}

    public record CsrfResponse(String token, String headerName, String parameterName) {}

    public record CurrentUserResponse(
            UUID id,
            String email,
            String displayName,
            UserStatus status,
            Instant emailVerifiedAt,
            Set<UserRole> roles
    ) {
        public static CurrentUserResponse from(AppUser user) {
            return new CurrentUserResponse(
                    user.getId(), user.getEmail(), user.getDisplayName(), user.getStatus(),
                    user.getEmailVerifiedAt(), user.getRoles());
        }
    }

    public record SessionResponse(
            String id,
            Instant createdAt,
            Instant lastAccessedAt,
            Instant expiresAt,
            boolean current,
            String ipAddress,
            String userAgent
    ) {}
}
