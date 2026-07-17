package com.financeflow.tracker.auth.application;

import com.financeflow.tracker.auth.domain.TokenPurpose;
import com.financeflow.tracker.auth.domain.UserToken;
import com.financeflow.tracker.auth.domain.UserTokenRepository;
import com.financeflow.tracker.common.error.ApiException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class TokenService {
    private final SecureRandom secureRandom = new SecureRandom();
    private final UserTokenRepository tokens;

    public TokenService(UserTokenRepository tokens) { this.tokens = tokens; }

    public IssuedToken issue(UUID userId, TokenPurpose purpose, Duration lifetime) {
        tokens.deleteAllByUserIdAndPurpose(userId, purpose);
        byte[] raw = new byte[32];
        secureRandom.nextBytes(raw);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        UserToken token = tokens.save(UserToken.create(
                userId, purpose, hash(value), Instant.now().plus(lifetime)));
        return new IssuedToken(value, token.getExpiresAt());
    }

    public UserToken requireUsable(String rawToken, TokenPurpose purpose) {
        UserToken token = tokens.findByTokenHashAndPurpose(hash(rawToken), purpose)
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "The token is invalid or expired."));
        if (!token.isUsable(Instant.now())) {
            throw ApiException.badRequest("INVALID_TOKEN", "The token is invalid or expired.");
        }
        return token;
    }

    public String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    public record IssuedToken(String value, Instant expiresAt) {}
}
