package com.financeflow.tracker.auth.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserTokenRepository extends JpaRepository<UserToken, UUID> {
    Optional<UserToken> findByTokenHashAndPurpose(String tokenHash, TokenPurpose purpose);
    void deleteAllByUserIdAndPurpose(UUID userId, TokenPurpose purpose);
}
