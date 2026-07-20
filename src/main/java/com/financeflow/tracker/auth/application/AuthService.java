package com.financeflow.tracker.auth.application;

import com.financeflow.tracker.audit.application.SecurityAuditService;
import com.financeflow.tracker.audit.domain.AuditResult;
import com.financeflow.tracker.audit.domain.SecurityAuditEvent;
import com.financeflow.tracker.auth.api.AuthDtos.CurrentUserResponse;
import com.financeflow.tracker.auth.api.AuthDtos.RegisterRequest;
import com.financeflow.tracker.auth.api.AuthDtos.SessionResponse;
import com.financeflow.tracker.auth.domain.TokenPurpose;
import com.financeflow.tracker.auth.domain.UserToken;
import com.financeflow.tracker.category.domain.BudgetBucket;
import com.financeflow.tracker.category.domain.ExpenseCategory;
import com.financeflow.tracker.category.domain.ExpenseCategoryRepository;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import com.financeflow.tracker.common.web.EmailNormalizer;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.financial.application.FinancialPlanService;
import com.financeflow.tracker.notification.application.EmailOutboxService;
import com.financeflow.tracker.notification.application.SecurityAlertService;
import com.financeflow.tracker.payment.domain.PaymentMethod;
import com.financeflow.tracker.payment.domain.PaymentMethodRepository;
import com.financeflow.tracker.payment.domain.PaymentMethodType;
import com.financeflow.tracker.user.domain.AppUser;
import com.financeflow.tracker.user.domain.AppUserRepository;
import com.financeflow.tracker.user.domain.UserStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {
    public static final String SESSION_IP = "FINANCE_FLOW_IP";
    public static final String SESSION_USER_AGENT = "FINANCE_FLOW_USER_AGENT";

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final EmailOutboxService outbox;
    private final SecurityAuditService audit;
    private final SecurityAlertService securityAlerts;
    private final FinancialPlanService financialPlans;
    private final ExpenseCategoryRepository categories;
    private final PaymentMethodRepository paymentMethods;
    private final FindByIndexNameSessionRepository<? extends Session> sessions;
    private final String frontendUrl;
    private final int verificationHours;
    private final int resetMinutes;
    private final int failedLoginLimit;
    private final int lockMinutes;

    public AuthService(
            AppUserRepository users,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            EmailOutboxService outbox,
            SecurityAuditService audit,
            SecurityAlertService securityAlerts,
            FinancialPlanService financialPlans,
            ExpenseCategoryRepository categories,
            PaymentMethodRepository paymentMethods,
            FindByIndexNameSessionRepository<? extends Session> sessions,
            @Value("${app.frontend-base-url:http://localhost:5173}") String frontendUrl,
            @Value("${app.security.verification-token-hours:24}") int verificationHours,
            @Value("${app.security.reset-token-minutes:30}") int resetMinutes,
            @Value("${app.security.failed-login-limit:5}") int failedLoginLimit,
            @Value("${app.security.lock-minutes:15}") int lockMinutes) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.outbox = outbox;
        this.audit = audit;
        this.securityAlerts = securityAlerts;
        this.financialPlans = financialPlans;
        this.categories = categories;
        this.paymentMethods = paymentMethods;
        this.sessions = sessions;
        this.frontendUrl = frontendUrl;
        this.verificationHours = verificationHours;
        this.resetMinutes = resetMinutes;
        this.failedLoginLimit = failedLoginLimit;
        this.lockMinutes = lockMinutes;
    }

    @Transactional
    public void register(RegisterRequest request, RequestMetadata metadata) {
        PasswordPolicy.validate(request.password());
        String normalized = EmailNormalizer.normalize(request.email());
        if (users.existsByEmailNormalized(normalized)) {
            return;
        }

        AppUser user = users.save(AppUser.pending(
                request.email(), normalized, passwordEncoder.encode(request.password()), request.displayName()));
        financialPlans.createDefaults(user.getId());
        createDefaultCategories(user.getId());
        createDefaultPaymentMethods(user.getId());

        TokenService.IssuedToken issued = tokenService.issue(
                user.getId(), TokenPurpose.EMAIL_VERIFICATION, Duration.ofHours(verificationHours));
        outbox.enqueueVerification(user.getEmail(), user.getDisplayName(), verificationLink(issued.value()));
        audit.record(user.getId(), "ACCOUNT_REGISTERED", AuditResult.SUCCESS, metadata,
                "USER", user.getId().toString(), Map.of());
    }

    @Transactional
    public void verifyEmail(String rawToken, RequestMetadata metadata) {
        UserToken token = tokenService.requireUsable(rawToken, TokenPurpose.EMAIL_VERIFICATION);
        AppUser user = users.findById(token.getUserId())
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "The token is invalid or expired."));
        if (user.getStatus() == UserStatus.PENDING_VERIFICATION) {
            user.verifyEmail();
        }
        token.consume();
        audit.record(user.getId(), "EMAIL_VERIFIED", AuditResult.SUCCESS, metadata,
                "USER", user.getId().toString(), Map.of());
    }

    @Transactional
    public void resendVerification(String email) {
        users.findByEmailNormalized(EmailNormalizer.normalize(email))
                .filter(user -> user.getStatus() == UserStatus.PENDING_VERIFICATION)
                .ifPresent(user -> {
                    TokenService.IssuedToken issued = tokenService.issue(
                            user.getId(), TokenPurpose.EMAIL_VERIFICATION, Duration.ofHours(verificationHours));
                    outbox.enqueueVerification(user.getEmail(), user.getDisplayName(), verificationLink(issued.value()));
                });
    }

    @Transactional
    public void forgotPassword(String email, RequestMetadata metadata) {
        users.findByEmailNormalized(EmailNormalizer.normalize(email))
                .filter(user -> user.getStatus() == UserStatus.ACTIVE || user.getStatus() == UserStatus.LOCKED)
                .ifPresent(user -> {
                    TokenService.IssuedToken issued = tokenService.issue(
                            user.getId(), TokenPurpose.PASSWORD_RESET, Duration.ofMinutes(resetMinutes));
                    outbox.enqueuePasswordReset(user.getEmail(), user.getDisplayName(), resetLink(issued.value()));
                    audit.record(user.getId(), "PASSWORD_RESET_REQUESTED", AuditResult.SUCCESS, metadata,
                            "USER", user.getId().toString(), Map.of());
                });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword, RequestMetadata metadata) {
        PasswordPolicy.validate(newPassword);
        UserToken token = tokenService.requireUsable(rawToken, TokenPurpose.PASSWORD_RESET);
        AppUser user = users.findById(token.getUserId())
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "The token is invalid or expired."));
        user.changePassword(passwordEncoder.encode(newPassword));
        token.consume();
        revokeAllSessions(user.getEmailNormalized(), null);
        SecurityAuditEvent event = audit.record(user.getId(), "PASSWORD_RESET_COMPLETED", AuditResult.SUCCESS, metadata,
                "USER", user.getId().toString(), Map.of());
        securityAlerts.passwordChanged(event);
    }

    @Transactional
    public void changePassword(String currentPassword, String newPassword, String currentSessionId,
                               RequestMetadata metadata) {
        PasswordPolicy.validate(newPassword);
        UUID userId = CurrentUser.requireId();
        AppUser user = requireUser(userId);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw ApiException.badRequest("CURRENT_PASSWORD_INVALID", "The current password is incorrect.");
        }
        user.changePassword(passwordEncoder.encode(newPassword));
        revokeAllSessions(user.getEmailNormalized(), currentSessionId);
        SecurityAuditEvent event = audit.record(userId, "PASSWORD_CHANGED", AuditResult.SUCCESS, metadata,
                "USER", userId.toString(), Map.of());
        securityAlerts.passwordChanged(event);
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse currentUser() {
        return CurrentUserResponse.from(requireUser(CurrentUser.requireId()));
    }

    @Transactional
    public void recordLoginFailure(String email, RequestMetadata metadata) {
        users.findByEmailNormalized(EmailNormalizer.normalize(email)).ifPresent(user -> {
            Instant now = Instant.now();
            user.unlockIfExpired(now);
            if (user.getStatus() == UserStatus.ACTIVE) {
                user.recordFailedLogin(failedLoginLimit, now.plus(Duration.ofMinutes(lockMinutes)));
            }
            audit.record(user.getId(), "LOGIN", AuditResult.FAILURE, metadata,
                    "USER", user.getId().toString(), Map.of());
        });
    }

    @Transactional
    public CurrentUserResponse recordLoginSuccess(UUID userId, RequestMetadata metadata) {
        AppUser user = requireUser(userId);
        user.recordSuccessfulLogin();
        SecurityAuditEvent event = audit.record(userId, "LOGIN", AuditResult.SUCCESS, metadata,
                "USER", userId.toString(), Map.of());
        securityAlerts.login(event);
        return CurrentUserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> listSessions(String currentSessionId) {
        AppUser user = requireUser(CurrentUser.requireId());
        return sessions.findByPrincipalName(user.getEmailNormalized()).entrySet().stream()
                .map(entry -> toSessionResponse(entry.getKey(), entry.getValue(), currentSessionId))
                .sorted(Comparator.comparing(SessionResponse::lastAccessedAt).reversed())
                .toList();
    }

    @Transactional
    public void revokeSession(String sessionId, String currentSessionId, RequestMetadata metadata) {
        AppUser user = requireUser(CurrentUser.requireId());
        if (sessionId.equals(currentSessionId)) {
            throw ApiException.badRequest("CURRENT_SESSION_REVOKE", "Use logout to end the current session.");
        }
        if (!sessions.findByPrincipalName(user.getEmailNormalized()).containsKey(sessionId)) {
            throw ApiException.notFound("SESSION_NOT_FOUND", "Session was not found.");
        }
        sessions.deleteById(sessionId);
        audit.record(user.getId(), "SESSION_REVOKED", AuditResult.SUCCESS, metadata,
                "SESSION", sessionId, Map.of());
    }

    @Transactional
    public int revokeOtherSessions(String currentSessionId, RequestMetadata metadata) {
        AppUser user = requireUser(CurrentUser.requireId());
        int revoked = revokeAllSessions(user.getEmailNormalized(), currentSessionId);
        audit.record(user.getId(), "OTHER_SESSIONS_REVOKED", AuditResult.SUCCESS, metadata,
                "USER", user.getId().toString(), Map.of("count", revoked));
        return revoked;
    }

    private int revokeAllSessions(String principalName, String sessionToKeep) {
        int count = 0;
        for (String sessionId : sessions.findByPrincipalName(principalName).keySet()) {
            if (sessionToKeep == null || !sessionToKeep.equals(sessionId)) {
                sessions.deleteById(sessionId);
                count++;
            }
        }
        return count;
    }

    private SessionResponse toSessionResponse(String id, Session session, String currentSessionId) {
        Instant expiresAt = session.getLastAccessedTime().plus(session.getMaxInactiveInterval());
        return new SessionResponse(
                id, session.getCreationTime(), session.getLastAccessedTime(), expiresAt,
                id.equals(currentSessionId),
                session.getAttribute(SESSION_IP),
                session.getAttribute(SESSION_USER_AGENT)
        );
    }

    private AppUser requireUser(UUID userId) {
        return users.findById(userId)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User was not found."));
    }

    private void createDefaultCategories(UUID userId) {
        categories.saveAll(List.of(
                ExpenseCategory.create(userId, "Life Infrastructure", BudgetBucket.NEED, "#5CA786", "home", 10),
                ExpenseCategory.create(userId, "Future Me", BudgetBucket.SAVING, "#9A8EC4", "piggy-bank", 20),
                ExpenseCategory.create(userId, "Performance & Growth", BudgetBucket.NEED, "#6D9ECF", "trending-up", 30),
                ExpenseCategory.create(userId, "Relationships & Generosity", BudgetBucket.WANT, "#DCA365", "heart", 40),
                ExpenseCategory.create(userId, "Lifestyle Enjoyment", BudgetBucket.WANT, "#E79A95", "sparkles", 50)
        ));
    }

    private void createDefaultPaymentMethods(UUID userId) {
        paymentMethods.saveAll(List.of(
                PaymentMethod.create(userId, "Credit Card", PaymentMethodType.CREDIT_CARD, 10),
                PaymentMethod.create(userId, "Debit Card", PaymentMethodType.DEBIT_CARD, 20),
                PaymentMethod.create(userId, "UPI", PaymentMethodType.UPI, 30),
                PaymentMethod.create(userId, "Cash", PaymentMethodType.CASH, 40),
                PaymentMethod.create(userId, "Bank Transfer", PaymentMethodType.BANK_TRANSFER, 50)
        ));
    }

    private String verificationLink(String token) {
        return UriComponentsBuilder.fromUriString(frontendUrl)
                .path("/verify-email").queryParam("token", token).build().toUriString();
    }

    private String resetLink(String token) {
        return UriComponentsBuilder.fromUriString(frontendUrl)
                .path("/reset-password").queryParam("token", token).build().toUriString();
    }
}
