package com.financeflow.tracker.auth.api;

import com.financeflow.tracker.auth.api.AuthDtos.ChangePasswordRequest;
import com.financeflow.tracker.auth.api.AuthDtos.CsrfResponse;
import com.financeflow.tracker.auth.api.AuthDtos.CurrentUserResponse;
import com.financeflow.tracker.auth.api.AuthDtos.EmailRequest;
import com.financeflow.tracker.auth.api.AuthDtos.LoginRequest;
import com.financeflow.tracker.auth.api.AuthDtos.MessageResponse;
import com.financeflow.tracker.auth.api.AuthDtos.RegisterRequest;
import com.financeflow.tracker.auth.api.AuthDtos.ResetPasswordRequest;
import com.financeflow.tracker.auth.api.AuthDtos.SessionResponse;
import com.financeflow.tracker.auth.api.AuthDtos.TokenRequest;
import com.financeflow.tracker.auth.application.AuthService;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.web.EmailNormalizer;
import com.financeflow.tracker.common.web.RequestMetadata;
import com.financeflow.tracker.security.AppUserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private static final MessageResponse GENERIC_EMAIL_RESPONSE =
            new MessageResponse("If the account is eligible, an email will be sent shortly.");

    private final AuthService authService;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;

    public AuthController(AuthService authService, AuthenticationManager authenticationManager,
                          SecurityContextRepository securityContextRepository) {
        this.authService = authService;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
    }

    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken token) {
        return new CsrfResponse(token.getToken(), token.getHeaderName(), token.getParameterName());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest) {
        authService.register(request, RequestMetadata.from(httpRequest));
        return GENERIC_EMAIL_RESPONSE;
    }

    @PostMapping("/verify-email")
    public MessageResponse verifyEmail(@Valid @RequestBody TokenRequest request, HttpServletRequest httpRequest) {
        authService.verifyEmail(request.token(), RequestMetadata.from(httpRequest));
        return new MessageResponse("Email verified. You can now sign in.");
    }

    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse resend(@Valid @RequestBody EmailRequest request) {
        authService.resendVerification(request.email());
        return GENERIC_EMAIL_RESPONSE;
    }

    @PostMapping("/login")
    public CurrentUserResponse login(@Valid @RequestBody LoginRequest request,
                                     HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        RequestMetadata metadata = RequestMetadata.from(httpRequest);
        try {
            Authentication authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(
                            EmailNormalizer.normalize(request.email()), request.password()));
            HttpSession session = httpRequest.getSession(true);
            httpRequest.changeSessionId();
            session = httpRequest.getSession(false);
            session.setAttribute(AuthService.SESSION_IP, metadata.ipAddress());
            session.setAttribute(AuthService.SESSION_USER_AGENT, metadata.userAgent());

            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            securityContextRepository.saveContext(context, httpRequest, httpResponse);

            AppUserPrincipal principal = (AppUserPrincipal) authentication.getPrincipal();
            return authService.recordLoginSuccess(principal.userId(), metadata);
        } catch (AuthenticationException exception) {
            authService.recordLoginFailure(request.email(), metadata);
            throw ApiException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect.");
        }
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        new SecurityContextLogoutHandler().logout(request, response, authentication);
    }

    @GetMapping("/me")
    public CurrentUserResponse me() { return authService.currentUser(); }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse forgot(@Valid @RequestBody EmailRequest request, HttpServletRequest httpRequest) {
        authService.forgotPassword(request.email(), RequestMetadata.from(httpRequest));
        return GENERIC_EMAIL_RESPONSE;
    }

    @PostMapping("/reset-password")
    public MessageResponse reset(@Valid @RequestBody ResetPasswordRequest request, HttpServletRequest httpRequest) {
        authService.resetPassword(request.token(), request.newPassword(), RequestMetadata.from(httpRequest));
        return new MessageResponse("Password reset. Sign in with your new password.");
    }

    @PostMapping("/change-password")
    public MessageResponse change(@Valid @RequestBody ChangePasswordRequest request,
                                  HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(false);
        authService.changePassword(request.currentPassword(), request.newPassword(),
                session == null ? null : session.getId(), RequestMetadata.from(httpRequest));
        return new MessageResponse("Password changed.");
    }

    @GetMapping("/sessions")
    public List<SessionResponse> sessions(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return authService.listSessions(session == null ? null : session.getId());
    }

    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable String sessionId, HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        authService.revokeSession(sessionId, session == null ? null : session.getId(), RequestMetadata.from(request));
    }

    @DeleteMapping("/sessions/others")
    public MessageResponse revokeOthers(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        int count = authService.revokeOtherSessions(
                session == null ? null : session.getId(), RequestMetadata.from(request));
        return new MessageResponse(count + " other session(s) revoked.");
    }
}
