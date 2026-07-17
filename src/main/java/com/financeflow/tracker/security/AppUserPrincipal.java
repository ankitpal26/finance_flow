package com.financeflow.tracker.security;

import com.financeflow.tracker.user.domain.AppUser;
import com.financeflow.tracker.user.domain.UserRole;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

public final class AppUserPrincipal implements UserDetails, CredentialsContainer {
    @Serial
    private static final long serialVersionUID = 1L;

    private final UUID userId;
    private final String email;
    private String passwordHash;
    private final String displayName;
    private final boolean enabled;
    private final boolean accountNonLocked;
    private final Collection<? extends GrantedAuthority> authorities;

    private AppUserPrincipal(UUID userId, String email, String passwordHash, String displayName,
                             boolean enabled, boolean accountNonLocked,
                             Collection<? extends GrantedAuthority> authorities) {
        this.userId = userId;
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.enabled = enabled;
        this.accountNonLocked = accountNonLocked;
        this.authorities = authorities;
    }

    public static AppUserPrincipal from(AppUser user) {
        var authorities = user.getRoles().stream()
                .map(UserRole::name)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
        return new AppUserPrincipal(
                user.getId(), user.getEmailNormalized(), user.getPasswordHash(), user.getDisplayName(),
                user.canAuthenticate(Instant.now()),
                user.getLockedUntil() == null || !user.getLockedUntil().isAfter(Instant.now()),
                authorities
        );
    }

    public UUID userId() { return userId; }
    public String displayName() { return displayName; }

    @Override public Collection<? extends GrantedAuthority> getAuthorities() { return authorities; }
    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return email; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return accountNonLocked; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return enabled; }
    @Override public void eraseCredentials() { this.passwordHash = null; }
}
