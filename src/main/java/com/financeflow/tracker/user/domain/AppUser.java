package com.financeflow.tracker.user.domain;

import com.financeflow.tracker.common.domain.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "app_user")
public class AppUser extends BaseEntity {
    @Column(nullable = false, length = 320)
    private String email;

    @Column(name = "email_normalized", nullable = false, length = 320)
    private String emailNormalized;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private UserStatus status;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_role", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    private Set<UserRole> roles = new HashSet<>();

    protected AppUser() {}

    public static AppUser pending(String email, String normalizedEmail, String passwordHash, String displayName) {
        AppUser user = new AppUser();
        user.email = email.strip();
        user.emailNormalized = normalizedEmail;
        user.passwordHash = passwordHash;
        user.displayName = displayName.strip();
        user.status = UserStatus.PENDING_VERIFICATION;
        user.roles.add(UserRole.USER);
        return user;
    }

    public String getEmail() { return email; }
    public String getEmailNormalized() { return emailNormalized; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public UserStatus getStatus() { return status; }
    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public int getFailedLoginCount() { return failedLoginCount; }
    public Instant getLockedUntil() { return lockedUntil; }
    public Set<UserRole> getRoles() { return Set.copyOf(roles); }

    public void verifyEmail() {
        this.status = UserStatus.ACTIVE;
        this.emailVerifiedAt = Instant.now();
        this.failedLoginCount = 0;
        this.lockedUntil = null;
    }

    public void updateDisplayName(String displayName) {
        this.displayName = displayName.strip();
    }

    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        this.failedLoginCount = 0;
        this.lockedUntil = null;
        if (status == UserStatus.LOCKED) status = UserStatus.ACTIVE;
    }

    public void recordFailedLogin(int failureLimit, Instant lockedUntil) {
        this.failedLoginCount++;
        if (this.failedLoginCount >= failureLimit) {
            this.status = UserStatus.LOCKED;
            this.lockedUntil = lockedUntil;
        }
    }

    public void recordSuccessfulLogin() {
        this.failedLoginCount = 0;
        this.lockedUntil = null;
        if (this.status == UserStatus.LOCKED) this.status = UserStatus.ACTIVE;
    }

    public void unlockIfExpired(Instant now) {
        if (status == UserStatus.LOCKED && lockedUntil != null && !lockedUntil.isAfter(now)) {
            status = UserStatus.ACTIVE;
            failedLoginCount = 0;
            lockedUntil = null;
        }
    }

    public void requestDeletion() {
        this.status = UserStatus.DELETION_PENDING;
    }

    public boolean canAuthenticate(Instant now) {
        return status == UserStatus.ACTIVE
                && (lockedUntil == null || !lockedUntil.isAfter(now));
    }
}
