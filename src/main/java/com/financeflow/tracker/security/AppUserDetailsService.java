package com.financeflow.tracker.security;

import com.financeflow.tracker.common.web.EmailNormalizer;
import com.financeflow.tracker.user.domain.AppUser;
import com.financeflow.tracker.user.domain.AppUserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AppUserDetailsService implements UserDetailsService {
    private final AppUserRepository users;

    public AppUserDetailsService(AppUserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        AppUser user = users.findByEmailNormalized(EmailNormalizer.normalize(email))
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
        user.unlockIfExpired(Instant.now());
        return AppUserPrincipal.from(user);
    }
}
