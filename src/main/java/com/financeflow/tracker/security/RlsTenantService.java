package com.financeflow.tracker.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class RlsTenantService {
    private final JdbcTemplate jdbcTemplate;

    public RlsTenantService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void apply(UUID userId) {
        jdbcTemplate.queryForObject(
                "select set_config('app.user_id', ?, true)",
                String.class,
                userId.toString()
        );
    }
}
